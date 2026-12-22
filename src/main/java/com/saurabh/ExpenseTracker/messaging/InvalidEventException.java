package com.saurabh.ExpenseTracker.messaging;

/**
 * A message that can never be processed (bad JSON, missing fields, unknown schema version).
 * Registered as NOT retryable, so it goes straight to the dead-letter topic.
 */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message) {
        super(message);
    }

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
