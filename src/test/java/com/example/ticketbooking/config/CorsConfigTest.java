package com.example.ticketbooking.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CorsConfigTest {

    @Test
    void configuresTrimmedOriginsAndCustomIdempotencyAndCorrelationHeaders() {
        CorsConfig corsConfig = new CorsConfig();
        ReflectionTestUtils.setField(corsConfig, "allowedOrigins",
                " https://tickets.example.com , , http://localhost:8080 ");

        CorsConfigurationSource source = corsConfig.corsConfigurationSource();
        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/bookings"));

        assertNotNull(config);
        assertEquals(List.of("https://tickets.example.com", "http://localhost:8080"), config.getAllowedOrigins());
        assertTrue(config.getAllowedHeaders().contains("Idempotency-Key"));
        assertTrue(config.getAllowedHeaders().contains("X-Request-Id"));
        assertTrue(config.getExposedHeaders().contains("X-Idempotent-Replayed"));
        assertTrue(config.getExposedHeaders().contains("X-Request-Id"));
        assertEquals(Boolean.TRUE, config.getAllowCredentials());
        assertEquals(1800L, config.getMaxAge());
    }
}
