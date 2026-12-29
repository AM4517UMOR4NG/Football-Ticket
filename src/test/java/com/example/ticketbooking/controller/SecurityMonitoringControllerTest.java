package com.example.ticketbooking.controller;

import com.example.ticketbooking.security.SecurityAuditService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityMonitoringControllerTest {

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private SecurityMonitoringController controller;

    @Test
    void reportsSecurityStatusHealthAndFeatureFlags() {
        when(securityAuditService.isMaintenanceMode()).thenReturn(false);
        when(securityAuditService.getRecentAuditLogs()).thenReturn(List.of());

        ResponseEntity<Map<String, Object>> status = controller.getSecurityStatus();
        assertEquals(200, status.getStatusCode().value());
        assertEquals("HARDENED", status.getBody().get("securityLevel"));
        assertEquals(false, status.getBody().get("maintenanceMode"));

        ResponseEntity<Map<String, Object>> health = controller.getSecurityHealth();
        assertEquals("SECURE", health.getBody().get("status"));

        when(securityAuditService.isMaintenanceMode()).thenReturn(true);
        assertEquals("MAINTENANCE", controller.getSecurityHealth().getBody().get("status"));

        ResponseEntity<Map<String, Object>> features = controller.testSecurityFeatures();
        assertEquals("ENABLED", features.getBody().get("qrHmacSigning"));
        assertEquals(true, features.getBody().get("maintenanceMode"));
    }
}
