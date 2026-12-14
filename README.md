# CampusPrint — Lab & Exam-Week Print Shop Queue Manager

CampusPrint is a Java 21 / Spring Boot 3.3 microservice system for managing high-volume college campus print queues using event-driven architecture, database-per-service isolation, Redis wait-time caching, and stateless JWT RBAC at the API Gateway.

---

## Architecture Overview

```
                        +----------------------------------+
                        |     api-gateway (Port 8080)      |
                        |  Spring Cloud Gateway + WebFlux  |
                        |  /api/auth/login (JWT Issuer)    |
                        |  RBAC + X-User-Id / X-User-Role  |
                        +--------+----------------+--------+
                                 |                |
                ROLE_STUDENT     |                |  Public / ROLE_SHOPKEEPER
                                 v                v
        +----------------------------+        +-------------------------------+
        |   job-service (Port 8081)  |        |   queue-service (Port 8082)   |
        |   Cost calc (₹2 B&W /      |        |   Tokens T-101, T-102...      |
        |   ₹10 Color) & validation  |        |   @Version optimistic locking |
        +-------------+--------------+        +-------+---------------+-------+
                      |                               |               |
                      v                               v               v
              PostgreSQL (job_db)           PostgreSQL (queue_db)   Redis (wait-time)
                      |                               ^
                      +---- Kafka (print-jobs) -------+
                                (KRaft mode)
```

### Services & Ports
| Component | Port | Database / Store | Responsibility |
| --- | --- | --- | --- |
| `api-gateway` | `8080` | In-memory demo users | JWT login (`/api/auth/login`), RBAC, header forwarding (`X-User-Id`, `X-User-Role`) |
| `job-service` | `8081` | PostgreSQL `job_db` | Job validation, cost calculation, persistence, Kafka `PrintJobCreatedEvent` producer |
| `queue-service` | `8082` | PostgreSQL `queue_db` + Redis | Kafka consumer, sequential tokens (`T-101`+), wait-time cache, status transitions |
| Infrastructure | `5432`, `6379`, `9092` | Postgres 16, Redis 7, Kafka 3.8 (KRaft) | Managed via root `docker-compose.yml` |

### Demo Accounts
| Username | Password | Role |
| --- | --- | --- |
| `student1` / `student2` | `pass` | `ROLE_STUDENT` |
| `shopkeeper1` | `pass` | `ROLE_SHOPKEEPER` |

### Swagger UI URLs
- API Gateway: `http://localhost:8080/swagger-ui.html`
- Job Service: `http://localhost:8081/swagger-ui.html`
- Queue Service: `http://localhost:8082/swagger-ui.html`

---

## Startup Commands

### 1. Start Infrastructure (PostgreSQL, Redis, Kafka KRaft)
From `campus-print/`:
```bash
docker compose up -d
```

Verify all containers are healthy:
```bash
docker compose ps
```

### 2. Run Unit Tests
From `campus-print/`:
```bash
mvn test
```

### 3. Start All 3 Microservices (in separate terminals)
```bash
# Terminal 1 - job-service (8081)
cd job-service
mvn spring-boot:run

# Terminal 2 - queue-service (8082)
cd queue-service
mvn spring-boot:run

# Terminal 3 - api-gateway (8080)
cd api-gateway
mvn spring-boot:run
```

---

## End-to-End Demo Walkthrough (`curl`)

### Step 1: Login as Student (`student1`)
```bash
STUDENT_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"student1","password":"pass"}' | jq -r '.accessToken')
echo "$STUDENT_TOKEN"
```

*(PowerShell alternative)*:
```powershell
$STUDENT_TOKEN = (Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/auth/login" `
  -ContentType "application/json" `
  -Body '{"username":"student1","password":"pass"}').accessToken
```

### Step 2: Submit a Print Job (`ROLE_STUDENT`)
```bash
curl -s -X POST http://localhost:8080/api/jobs \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"fileName":"DBMS-Lab-Manual.pdf","pageCount":15,"copies":2,"isColor":false}' | jq
```
Expected cost: `15 pages * 2 copies * ₹2.00 = ₹60.00`. `job-service` persists to `job_db` and emits `PrintJobCreatedEvent` to Kafka topic `print-jobs`.

### Step 3: Check Student's Print Jobs (`ROLE_STUDENT`)
```bash
curl -s http://localhost:8080/api/jobs/my \
  -H "Authorization: Bearer $STUDENT_TOKEN" | jq
```

### Step 4: Check Live Estimated Wait Time (Public / `ROLE_STUDENT`)
```bash
curl -s http://localhost:8080/api/queue/wait-time | jq
```
Reads directly from Redis (`source: "REDIS_CACHE"`), or recalculates from `queue_db` and repopulates Redis on cache miss (`10 pages/min`).

### Step 5: Login as Shopkeeper (`shopkeeper1`)
```bash
SHOPKEEPER_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"shopkeeper1","password":"pass"}' | jq -r '.accessToken')
```

### Step 6: View Active Queue (`ROLE_SHOPKEEPER`)
```bash
curl -s http://localhost:8080/api/queue/active \
  -H "Authorization: Bearer $SHOPKEEPER_TOKEN" | jq
```
Returns ordered `QUEUED` and `PRINTING` entries (e.g., `T-101`).

### Step 7: Advance Queue Status (`QUEUED -> PRINTING -> READY -> COLLECTED`)
```bash
curl -s -X PATCH http://localhost:8080/api/queue/T-101/status \
  -H "Authorization: Bearer $SHOPKEEPER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"PRINTING"}' | jq

curl -s -X PATCH http://localhost:8080/api/queue/T-101/status \
  -H "Authorization: Bearer $SHOPKEEPER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"READY"}' | jq

curl -s -X PATCH http://localhost:8080/api/queue/T-101/status \
  -H "Authorization: Bearer $SHOPKEEPER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"COLLECTED"}' | jq
```

### Step 8: Verify RBAC & Transition Guardrails
- Student attempting shopkeeper endpoint (`GET /api/queue/active`) -> `403 Forbidden`
- Invalid transition (`QUEUED -> COLLECTED`) -> `409 Conflict`
- Unauthenticated `POST /api/jobs` -> `401 Unauthorized`
