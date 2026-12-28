package com.example.ticketbooking.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class SecurityAuditService {

    private static final Logger securityLogger = LoggerFactory.getLogger("SECURITY_AUDIT");
    private static final int MAX_AUDIT_LOG_ENTRIES = 500;
    private static final int MAX_TRACKED_IPS = 10_000;

    private final Map<String, FailedLoginAttempt> failedLoginAttempts = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<Map<String, Object>> recentAuditLogs = new ConcurrentLinkedDeque<>();
    private final AtomicLong auditEventSequence = new AtomicLong(1L);
    private final AtomicBoolean maintenanceMode = new AtomicBoolean(false);

    public boolean isMaintenanceMode() {
        return maintenanceMode.get();
    }

    public void setMaintenanceMode(boolean enabled, String actorUsername) {
        maintenanceMode.set(enabled);
        recordEvent("WARNING",
                "Maintenance mode " + (enabled ? "enabled" : "disabled"),
                actorUsername != null ? actorUsername : "admin",
                "system");
        securityLogger.warn("MAINTENANCE_MODE - Enabled: {}, Actor: {}, Timestamp: {}",
                enabled, actorUsername, LocalDateTime.now());
    }

    public void logAdminSecurityAction(String action, String actorUsername, String details) {
        recordEvent("WARNING", action + (details != null && !details.isBlank() ? " — " + details : ""),
                actorUsername != null ? actorUsername : "admin", "system");
        securityLogger.warn("ADMIN_SECURITY_ACTION - Action: {}, Actor: {}, Details: {}, Timestamp: {}",
                action, actorUsername, details, LocalDateTime.now());
    }

    public void logPasswordChanged(String username) {
        recordEvent("INFO", "Password changed and previous JWT tokens revoked", username, "self");
        securityLogger.info("PASSWORD_CHANGED - Username: {}, Timestamp: {}", username, LocalDateTime.now());
    }

    public void logLoginAttempt(String username, String ipAddress, boolean success) {
        if (success) {
            securityLogger.info("SUCCESSFUL_LOGIN - Username: {}, IP: {}, Timestamp: {}",
                    username, ipAddress, LocalDateTime.now());
            recordEvent("INFO", "Login successful", username, ipAddress);
            failedLoginAttempts.remove(ipAddress);
        } else {
            securityLogger.warn("FAILED_LOGIN - Username: {}, IP: {}, Timestamp: {}",
                    username, ipAddress, LocalDateTime.now());
            recordEvent("WARNING", "Failed login attempt", username, ipAddress);
            trackFailedAttempt(ipAddress);
        }
    }

    public void logRegistrationAttempt(String username, String email, String ipAddress, boolean success) {
        if (success) {
            securityLogger.info("SUCCESSFUL_REGISTRATION - Username: {}, Email: {}, IP: {}, Timestamp: {}",
                    username, email, ipAddress, LocalDateTime.now());
            recordEvent("INFO", "User registered", username, ipAddress);
        } else {
            securityLogger.warn("FAILED_REGISTRATION - Username: {}, Email: {}, IP: {}, Timestamp: {}",
                    username, email, ipAddress, LocalDateTime.now());
            recordEvent("WARNING", "Registration failed", username, ipAddress);
        }
    }

    public void logUnauthorizedAccess(String endpoint, String ipAddress, String reason) {
        securityLogger.warn("UNAUTHORIZED_ACCESS - Endpoint: {}, IP: {}, Reason: {}, Timestamp: {}",
                endpoint, ipAddress, reason, LocalDateTime.now());
        recordEvent("WARNING", "Unauthorized access to " + endpoint + " (" + reason + ")", "anonymous", ipAddress);
    }

    public void logRateLimitExceeded(String ipAddress, String endpoint) {
        securityLogger.warn("RATE_LIMIT_EXCEEDED - IP: {}, Endpoint: {}, Timestamp: {}",
                ipAddress, endpoint, LocalDateTime.now());
        recordEvent("WARNING", "Rate limit exceeded on " + endpoint, "anonymous", ipAddress);
    }

    public void logSuspiciousActivity(String activity, String ipAddress, String details) {
        securityLogger.error("SUSPICIOUS_ACTIVITY - Activity: {}, IP: {}, Details: {}, Timestamp: {}",
                activity, ipAddress, details, LocalDateTime.now());
        recordEvent("ERROR", activity + ": " + details, "system", ipAddress);
    }

    public List<Map<String, Object>> getRecentAuditLogs() {
        return new ArrayList<>(recentAuditLogs);
    }

    public boolean isIpBlocked(String ipAddress) {
        FailedLoginAttempt attempt = failedLoginAttempts.get(ipAddress);
        if (attempt != null) {
            if (attempt.getLastAttemptTime().isBefore(LocalDateTime.now().minusMinutes(15))) {
                failedLoginAttempts.remove(ipAddress, attempt);
                return false;
            }
            return attempt.getFailedAttempts() >= 5;
        }
        return false;
    }

    private void recordEvent(String level, String message, String user, String ip) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", auditEventSequence.getAndIncrement());
        entry.put("timestamp", LocalDateTime.now());
        entry.put("level", level);
        entry.put("message", message);
        entry.put("user", user != null ? user : "unknown");
        entry.put("ip", ip != null ? ip : "unknown");
        recentAuditLogs.addFirst(entry);
        while (recentAuditLogs.size() > MAX_AUDIT_LOG_ENTRIES) {
            recentAuditLogs.pollLast();
        }
    }

    private void trackFailedAttempt(String ipAddress) {
        LocalDateTime now = LocalDateTime.now();
        if (failedLoginAttempts.size() >= MAX_TRACKED_IPS) {
            LocalDateTime expiryCutoff = now.minusMinutes(15);
            failedLoginAttempts.entrySet().removeIf(e -> e.getValue().getLastAttemptTime().isBefore(expiryCutoff));
        }
        failedLoginAttempts.compute(ipAddress, (key, existing) -> {
            if (existing == null || existing.getLastAttemptTime().isBefore(now.minusMinutes(15))) {
                return new FailedLoginAttempt(now, 1);
            } else {
                existing.incrementAttempts();
                existing.setLastAttemptTime(now);
                return existing;
            }
        });
    }

    private static class FailedLoginAttempt {
        private LocalDateTime lastAttemptTime;
        private int failedAttempts;

        public FailedLoginAttempt(LocalDateTime lastAttemptTime, int failedAttempts) {
            this.lastAttemptTime = lastAttemptTime;
            this.failedAttempts = failedAttempts;
        }

        public LocalDateTime getLastAttemptTime() {
            return lastAttemptTime;
        }

        public void setLastAttemptTime(LocalDateTime lastAttemptTime) {
            this.lastAttemptTime = lastAttemptTime;
        }

        public int getFailedAttempts() {
            return failedAttempts;
        }

        public void incrementAttempts() {
            this.failedAttempts++;
        }
    }
}