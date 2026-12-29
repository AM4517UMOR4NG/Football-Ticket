package com.example.ticketbooking.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

import static org.junit.jupiter.api.Assertions.*;

class CustomExceptionsTest {

    @Test
    void idempotencyConflictExceptionPreservesMessage() {
        IdempotencyConflictException ex = new IdempotencyConflictException("Payload mismatch");
        assertEquals("Payload mismatch", ex.getMessage());
        assertInstanceOf(RuntimeException.class, ex);
    }

    @Test
    void resourceNotFoundExceptionDeclaresNotFoundStatusAndMessage() {
        ResourceNotFoundException ex = new ResourceNotFoundException("Event 42 missing");
        assertEquals("Event 42 missing", ex.getMessage());

        ResponseStatus status = ResourceNotFoundException.class.getAnnotation(ResponseStatus.class);
        assertNotNull(status);
        assertEquals(HttpStatus.NOT_FOUND, status.value());
    }
}
