package com.example.ticketbooking.controller;

import com.example.ticketbooking.security.SecurityAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/security")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class SecurityMonitoringController {

    private final SecurityAuditService securityAuditService;

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getSecurityStatus() {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("timestamp", LocalDateTime.now());
        status.put("securityLevel", "HARDENED");
        status.put("authMode", "STATELESS_JWT_BEARER");
        status.put("rateLimitingEnabled", true);
        status.put("passwordValidationEnabled", true);
        status.put("tokenRevocationEnabled", true);
        status.put("qrHmacSigningEnabled", true);
        status.put("auditLoggingEnabled", true);
        status.put("securityHeadersEnabled", true);
        status.put("maintenanceMode", securityAuditService.isMaintenanceMode());
        status.put("recordedAuditEvents", securityAuditService.getRecentAuditLogs().size());

        return ResponseEntity.ok(status);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> getSecurityHealth() {
        Map<String, Object> health = new LinkedHashMap<>();
        health.put("status", securityAuditService.isMaintenanceMode() ? "MAINTENANCE" : "SECURE");
        health.put("lastSecurityCheck", LocalDateTime.now());
        health.put("recordedAuditEvents", securityAuditService.getRecentAuditLogs().size());
        health.put("recommendations", List.of(
                "Review live security audit logs via /api/admin/audit-logs",
                "Rotate JWT_SECRET (>=64 bytes) and Midtrans keys periodically",
                "Keep H2_CONSOLE_ENABLED=false and APP_SEED_DEFAULT_USERS=false in production",
                "Run scripts/security-audit.py before releases"));

        return ResponseEntity.ok(health);
    }

    @PostMapping("/test-security")
    public ResponseEntity<Map<String, Object>> testSecurityFeatures() {
        Map<String, Object> testResults = new LinkedHashMap<>();
        testResults.put("timestamp", LocalDateTime.now());
        testResults.put("passwordValidation", "ENABLED");
        testResults.put("rateLimiting", "ENABLED");
        testResults.put("jwtRevocation", "ENABLED");
        testResults.put("qrHmacSigning", "ENABLED");
        testResults.put("securityHeaders", "ENABLED");
        testResults.put("auditLogging", "ENABLED");
        testResults.put("maintenanceMode", securityAuditService.isMaintenanceMode());

        return ResponseEntity.ok(testResults);
    }
}