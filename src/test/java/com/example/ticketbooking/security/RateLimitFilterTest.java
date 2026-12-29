package com.example.ticketbooking.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitFilterTest {

    private RateLimitFilter filter;
    private SecurityAuditService auditService;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter();
        auditService = new SecurityAuditService();
        ReflectionTestUtils.setField(filter, "securityAuditService", auditService);
        ReflectionTestUtils.setField(filter, "maxRequestsPerMinute", 2);
        ReflectionTestUtils.setField(filter, "maxRequestsPerHour", 10);
        ReflectionTestUtils.setField(filter, "maxBookingRequestsPerMinute", 2);
        ReflectionTestUtils.setField(filter, "trustProxyHeaders", false);
    }

    @Test
    void enforcesAuthRateLimitAndResetsCleanly() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilterInternal(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilterInternal(blockedReq, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getContentAsString()).contains("Rate limit exceeded");

        filter.reset();
        MockHttpServletRequest afterResetReq = new MockHttpServletRequest("POST", "/api/auth/login");
        afterResetReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse afterResetRes = new MockHttpServletResponse();
        filter.doFilterInternal(afterResetReq, afterResetRes, new MockFilterChain());
        assertThat(afterResetRes.getStatus()).isEqualTo(200);
    }

    @Test
    void enforcesBookingPostRateLimit() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/bookings");
            req.setRemoteAddr("10.0.0.2");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilterInternal(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/api/bookings");
        blocked.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilterInternal(blocked, blockedRes, new MockFilterChain());
        assertThat(blockedRes.getStatus()).isEqualTo(429);
    }

    @Test
    void maintenanceModeBlocksPublicApisButAllowsAdminWebhookLoginAndActuator() throws Exception {
        auditService.setMaintenanceMode(true, "Alogo12");

        MockHttpServletRequest publicReq = new MockHttpServletRequest("GET", "/api/events");
        MockHttpServletResponse publicRes = new MockHttpServletResponse();
        filter.doFilterInternal(publicReq, publicRes, new MockFilterChain());
        assertThat(publicRes.getStatus()).isEqualTo(503);

        for (String allowedPath : new String[]{
                "/api/admin/stats", "/api/auth/login", "/api/payments/notification", "/actuator/health"
        }) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", allowedPath);
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilterInternal(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void ignoresSpoofedForwardedHeaderWhenTrustProxyDisabled() throws Exception {
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.setRemoteAddr("192.168.1.10");
            req.addHeader("X-Forwarded-For", "1.1.1." + i);
            filter.doFilterInternal(req, new MockHttpServletResponse(), new MockFilterChain());
        }

        MockHttpServletRequest third = new MockHttpServletRequest("POST", "/api/auth/login");
        third.setRemoteAddr("192.168.1.10");
        third.addHeader("X-Forwarded-For", "8.8.8.8");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilterInternal(third, res, new MockFilterChain());
        assertThat(res.getStatus()).isEqualTo(429);
    }
}
