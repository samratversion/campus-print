package com.campusprint.queue.exception;

public class QueueEntryNotFoundException extends RuntimeException {

    public QueueEntryNotFoundException(String tokenNumber) {
        super("Queue entry not found for token: " + tokenNumber);
    }
}
