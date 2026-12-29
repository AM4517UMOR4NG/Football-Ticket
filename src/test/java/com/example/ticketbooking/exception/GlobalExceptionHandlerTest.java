package com.example.ticketbooking.exception;

import com.example.ticketbooking.security.RequestCorrelationFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void mapsDomainExceptionsToExpectedHttpStatusesAndIncludesRequestId() {
        MDC.put(RequestCorrelationFilter.MDC_KEY, "trace-unit-01");
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/bookings");

        ResponseEntity<Map<String, Object>> badReq = handler.handleIllegalArgument(
                new IllegalArgumentException("Invalid quantity"), req);
        assertThat(badReq.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badReq.getBody()).containsEntry("requestId", "trace-unit-01")
                .containsEntry("path", "/api/bookings")
                .containsEntry("message", "Invalid quantity");

        ResponseEntity<Map<String, Object>> conflict = handler.handleIllegalState(
                new IdempotencyConflictException("Key reused with different payload"), req);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).containsEntry("error", "Conflict");

        ResponseEntity<Map<String, Object>> forbidden = handler.handleAccessDenied(
                new AccessDeniedException("Denied"), req);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        ResponseEntity<Map<String, Object>> notFound = handler.handleNotFound(
                new ResourceNotFoundException("Booking not found"), req);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        ResponseEntity<Map<String, Object>> methodNotAllowed = handler.handleMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("PATCH"), req);
        assertThat(methodNotAllowed.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    @Test
    void sanitizesUnexpectedRuntimeExceptionMessage() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/events");
        ResponseEntity<Map<String, Object>> res = handler.handleRuntime(
                new RuntimeException("jdbc:postgresql://secret-db-password leaked"), req);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(res.getBody()).containsEntry("message", "An unexpected error occurred");
        assertThat(res.getBody().toString()).doesNotContain("secret-db-password");
    }
}
