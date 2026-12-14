package com.campusprint.queue.service;

import com.campusprint.queue.dto.WaitTimeResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

@Service
public class QueueWaitTimeCacheService {

    private static final Logger log = LoggerFactory.getLogger(QueueWaitTimeCacheService.class);
    public static final String WAIT_TIME_CACHE_KEY = "campusprint:queue:wait-time";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration cacheTtl;

    public QueueWaitTimeCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${campusprint.queue.wait-time-cache-ttl-seconds:300}") long ttlSeconds
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.cacheTtl = Duration.ofSeconds(ttlSeconds);
    }

    public Optional<WaitTimeResponse> getCachedWaitTime() {
        try {
            String raw = redisTemplate.opsForValue().get(WAIT_TIME_CACHE_KEY);
            if (raw == null || raw.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw, WaitTimeResponse.class));
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Unable to read wait-time from Redis cache, falling back to DB: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void cacheWaitTime(WaitTimeResponse waitTime) {
        try {
            String payload = objectMapper.writeValueAsString(waitTime);
            redisTemplate.opsForValue().set(WAIT_TIME_CACHE_KEY, payload, cacheTtl);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Unable to update wait-time in Redis cache: {}", ex.getMessage());
        }
    }
}
