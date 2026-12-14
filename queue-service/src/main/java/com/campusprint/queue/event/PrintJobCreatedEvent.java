package com.campusprint.queue.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PrintJobCreatedEvent(
        UUID jobId,
        String studentId,
        String fileName,
        int pageCount,
        int copies,
        boolean isColor,
        BigDecimal totalCost,
        Instant createdAt
) {
}
