package com.example.ticketbooking.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class RateLimitFilterProxyTrustTest {

    private RateLimitFilter filter;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter();
        chain = mock(FilterChain.class);
        ReflectionTestUtils.setField(filter, "maxRequestsPerMinute", 1);
        ReflectionTestUtils.setField(filter, "maxRequestsPerHour", 10);
        ReflectionTestUtils.setField(filter, "maxBookingRequestsPerMinute", 10);
    }

    @Test
    void trustsForwardedHeadersOnlyWhenExplicitlyEnabled() throws Exception {
        ReflectionTestUtils.setField(filter, "trustProxyHeaders", true);

        MockHttpServletRequest clientA1 = new MockHttpServletRequest("POST", "/api/auth/login");
        clientA1.setRemoteAddr("10.0.0.1");
        clientA1.addHeader("X-Forwarded-For", "203.0.113.10, 10.0.0.1");
        MockHttpServletResponse resA1 = new MockHttpServletResponse();
        filter.doFilter(clientA1, resA1, chain);
        assertEquals(200, resA1.getStatus());

        // Different X-Forwarded-For client through same proxy gets its own bucket
        MockHttpServletRequest clientB = new MockHttpServletRequest("POST", "/api/auth/login");
        clientB.setRemoteAddr("10.0.0.1");
        clientB.addHeader("X-Real-IP", "203.0.113.20");
        MockHttpServletResponse resB = new MockHttpServletResponse();
        filter.doFilter(clientB, resB, chain);
        assertEquals(200, resB.getStatus());

        // Second request from clientA hits 429
        MockHttpServletRequest clientA2 = new MockHttpServletRequest("POST", "/api/auth/login");
        clientA2.setRemoteAddr("10.0.0.1");
        clientA2.addHeader("X-Forwarded-For", "203.0.113.10");
        MockHttpServletResponse resA2 = new MockHttpServletResponse();
        filter.doFilter(clientA2, resA2, chain);
        assertEquals(429, resA2.getStatus());
    }

    @Test
    void ignoresSpoofedProxyHeadersWhenTrustDisabled() throws Exception {
        ReflectionTestUtils.setField(filter, "trustProxyHeaders", false);

        MockHttpServletRequest first = new MockHttpServletRequest("POST", "/api/auth/login");
        first.setRemoteAddr("198.51.100.7");
        first.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(first, res1, chain);
        assertEquals(200, res1.getStatus());

        MockHttpServletRequest spoofed = new MockHttpServletRequest("POST", "/api/auth/login");
        spoofed.setRemoteAddr("198.51.100.7");
        spoofed.addHeader("X-Forwarded-For", "2.2.2.2");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(spoofed, res2, chain);
        assertEquals(429, res2.getStatus());
    }
}
