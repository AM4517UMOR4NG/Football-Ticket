package com.example.ticketbooking.exception;

/**
 * Thrown when a client reuses an Idempotency-Key with a conflicting request payload.
 */
public class IdempotencyConflictException extends RuntimeException {
    public IdempotencyConflictException(String message) {
        super(message);
    }
}
