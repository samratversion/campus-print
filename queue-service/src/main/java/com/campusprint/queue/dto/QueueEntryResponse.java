package com.campusprint.queue.dto;

import com.campusprint.queue.entity.QueueEntry;
import com.campusprint.queue.entity.QueueStatus;

import java.time.Instant;
import java.util.UUID;

public record QueueEntryResponse(
        UUID id,
        UUID jobId,
        String tokenNumber,
        QueueStatus status,
        int pageLoad,
        Instant updatedAt,
        Long version
) {
    public static QueueEntryResponse from(QueueEntry entry) {
        return new QueueEntryResponse(
                entry.getId(),
                entry.getJobId(),
                entry.getTokenNumber(),
                entry.getStatus(),
                entry.getPageLoad(),
                entry.getUpdatedAt(),
                entry.getVersion()
        );
    }
}
