package com.campusprint.queue.dto;

import com.campusprint.queue.entity.QueueStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateQueueStatusRequest(
        @NotNull(message = "Target queue status is required")
        QueueStatus status
) {
}
