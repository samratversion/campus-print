package com.campusprint.queue.dto;

import java.time.Instant;

public record WaitTimeResponse(
        int activeJobsCount,
        int totalPendingPages,
        int estimatedWaitMinutes,
        String source,
        Instant calculatedAt
) {
    public WaitTimeResponse withSource(String newSource) {
        return new WaitTimeResponse(
                activeJobsCount,
                totalPendingPages,
                estimatedWaitMinutes,
                newSource,
                calculatedAt
        );
    }
}
