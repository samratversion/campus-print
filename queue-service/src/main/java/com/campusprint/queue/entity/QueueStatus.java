package com.campusprint.queue.entity;

import java.util.Map;
import java.util.Set;

public enum QueueStatus {
    QUEUED,
    PRINTING,
    READY,
    COLLECTED;

    private static final Map<QueueStatus, Set<QueueStatus>> ALLOWED_TRANSITIONS = Map.of(
            QUEUED, Set.of(PRINTING),
            PRINTING, Set.of(READY),
            READY, Set.of(COLLECTED),
            COLLECTED, Set.of()
    );

    public boolean canTransitionTo(QueueStatus nextStatus) {
        return nextStatus != null && ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(nextStatus);
    }
}
