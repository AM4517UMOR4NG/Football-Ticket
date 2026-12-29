package com.example.ticketbooking.security;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAuditServiceEdgeCaseTest {

    @Test
    void successfulLoginResetsFailedAttemptLockoutAndNullInputsUseFallbacks() {
        SecurityAuditService service = new SecurityAuditService();
        String ip = "203.0.113.55";

        for (int i = 0; i < 4; i++) {
            service.logLoginAttempt("alice", ip, false);
        }
        assertFalse(service.isIpBlocked(ip));

        // 5th failure triggers temporary lockout
        service.logLoginAttempt("alice", ip, false);
        assertTrue(service.isIpBlocked(ip));

        // Successful login clears failed attempt tracker for that IP
        service.logLoginAttempt("alice", ip, true);
        assertFalse(service.isIpBlocked(ip));

        // Null actor/IP fallback safety
        service.setMaintenanceMode(true, null);
        service.logAdminSecurityAction("AUDIT_TEST", null, "");
        service.logSuspiciousActivity("TEST_ALERT", null, "details");

        List<Map<String, Object>> logs = service.getRecentAuditLogs();
        assertTrue(service.isMaintenanceMode());
        assertFalse(logs.isEmpty());
        assertEquals("unknown", logs.get(0).get("ip"));
    }

    @Test
    void auditLogBufferRemainsBoundedAt500Entries() {
        SecurityAuditService service = new SecurityAuditService();
        for (int i = 0; i < 540; i++) {
            service.logPasswordChanged("user-" + i);
        }
        assertEquals(500, service.getRecentAuditLogs().size());
    }
}
