package com.example.ticketbooking.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityAuditServiceTest {

    private SecurityAuditService service;

    @BeforeEach
    void setUp() {
        service = new SecurityAuditService();
    }

    @Test
    void blocksIpAfterFiveFailedLoginsAndClearsOnSuccessfulLogin() {
        String ip = "203.0.113.50";
        for (int i = 0; i < 4; i++) {
            service.logLoginAttempt("fan1", ip, false);
            assertThat(service.isIpBlocked(ip)).isFalse();
        }
        service.logLoginAttempt("fan1", ip, false);
        assertThat(service.isIpBlocked(ip)).isTrue();

        service.logLoginAttempt("fan1", ip, true);
        assertThat(service.isIpBlocked(ip)).isFalse();
    }

    @Test
    void togglesMaintenanceModeAndRecordsAuditEventsBoundedAt500() {
        assertThat(service.isMaintenanceMode()).isFalse();
        service.setMaintenanceMode(true, "Alogo12");
        assertThat(service.isMaintenanceMode()).isTrue();
        service.logAdminSecurityAction("FORCE_LOGOUT_ALL", "Alogo12", "revoked");
        service.logPasswordChanged("fan1");
        service.logRegistrationAttempt("fan2", "fan2@example.com", "127.0.0.1", true);
        service.logUnauthorizedAccess("/api/admin/users", "127.0.0.1", "no token");
        service.logRateLimitExceeded("127.0.0.1", "/api/auth/login");
        service.logSuspiciousActivity("QR_FORGERY", "127.0.0.1", "invalid HMAC");

        List<Map<String, Object>> logs = service.getRecentAuditLogs();
        assertThat(logs).hasSize(7);
        assertThat(logs.get(0).get("message").toString()).contains("QR_FORGERY");

        for (int i = 0; i < 520; i++) {
            service.logAdminSecurityAction("PING", "Alogo12", "#" + i);
        }
        assertThat(service.getRecentAuditLogs()).hasSize(500);
    }
}
