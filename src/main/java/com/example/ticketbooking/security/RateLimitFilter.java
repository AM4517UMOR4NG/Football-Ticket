package com.example.ticketbooking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final int MAX_TRACKED_BUCKETS = 10_000;

    private final Map<String, RequestCount> requestCounts = new ConcurrentHashMap<>();
    private final AtomicLong requestCounter = new AtomicLong(0L);

    @Autowired(required = false)
    private SecurityAuditService securityAuditService;

    @Value("${app.rate-limit.max-requests-per-minute:10}")
    private int maxRequestsPerMinute;

    @Value("${app.rate-limit.max-requests-per-hour:100}")
    private int maxRequestsPerHour;

    @Value("${app.rate-limit.booking-requests-per-minute:20}")
    private int maxBookingRequestsPerMinute;

    @Value("${app.security.trust-proxy-headers:false}")
    private boolean trustProxyHeaders;

    @Override
    protected void doFilterInternal(
            @org.springframework.lang.NonNull HttpServletRequest request,
            @org.springframework.lang.NonNull HttpServletResponse response,
            @org.springframework.lang.NonNull FilterChain filterChain) throws ServletException, IOException {

        String clientIp = getClientIpAddress(request);
        String requestPath = request.getRequestURI();
        String method = request.getMethod();

        // Enforce maintenance mode on public/user API endpoints while keeping admin, login, and payment webhooks accessible
        if (securityAuditService != null && securityAuditService.isMaintenanceMode()
                && isBlockedDuringMaintenance(requestPath)) {
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.getWriter().write(
                    "{\"error\":\"Service Unavailable\",\"message\":\"FootballTix is currently undergoing maintenance. Please try again shortly.\"}");
            return;
        }

        if (isAuthenticationEndpoint(requestPath)) {
            if (isRateLimitExceeded("auth:" + clientIp, maxRequestsPerMinute, maxRequestsPerHour)) {
                logger.warn("Auth rate limit exceeded for IP: {}", clientIp);
                if (securityAuditService != null) {
                    securityAuditService.logRateLimitExceeded(clientIp, requestPath);
                }
                writeRateLimitResponse(response);
                return;
            }
        } else if ("POST".equalsIgnoreCase(method) && "/api/bookings".equals(requestPath)) {
            int bookingHourlyLimit = Math.max(maxBookingRequestsPerMinute * 6, 120);
            if (isRateLimitExceeded("booking:" + clientIp, maxBookingRequestsPerMinute, bookingHourlyLimit)) {
                logger.warn("Booking rate limit exceeded for IP: {}", clientIp);
                if (securityAuditService != null) {
                    securityAuditService.logRateLimitExceeded(clientIp, requestPath);
                }
                writeRateLimitResponse(response);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    public void reset() {
        requestCounts.clear();
    }

    private boolean isBlockedDuringMaintenance(String path) {
        if (path == null || !path.startsWith("/api/")) {
            return false;
        }
        return !(path.startsWith("/api/admin/")
                || "/api/auth/login".equals(path)
                || "/api/auth/verify".equals(path)
                || "/api/payments/notification".equals(path));
    }

    private void writeRateLimitResponse(HttpServletResponse response) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setStatus(429);
        response.getWriter().write(
                "{\"error\":\"Rate limit exceeded\",\"message\":\"Too many requests. Please try again later.\"}");
    }

    private boolean isAuthenticationEndpoint(String path) {
        return "/api/auth/login".equals(path) ||
                "/api/auth/register".equals(path) ||
                "/api/auth/google".equals(path) ||
                "/api/profile/change-password".equals(path);
    }

    private boolean isRateLimitExceeded(String bucketKey, int perMinuteLimit, int perHourLimit) {
        Instant now = Instant.now();
        evictStaleBucketsIfNeeded(now);

        RequestCount count = requestCounts.computeIfAbsent(bucketKey, k -> new RequestCount());

        synchronized (count) {
            count.cleanOldEntries(now);

            if (count.getMinuteCount(now) >= perMinuteLimit ||
                    count.getHourCount() >= perHourLimit) {
                return true;
            }

            count.addRequest(now);
            return false;
        }
    }

    private void evictStaleBucketsIfNeeded(Instant now) {
        long seen = requestCounter.incrementAndGet();
        if (seen % 500 == 0 || requestCounts.size() >= MAX_TRACKED_BUCKETS) {
            Instant oneHourAgo = now.minusSeconds(3600);
            requestCounts.entrySet().removeIf(entry -> {
                RequestCount rc = entry.getValue();
                synchronized (rc) {
                    rc.cleanOldEntries(now);
                    return rc.isEmpty() || rc.isOlderThan(oneHourAgo);
                }
            });
        }
    }

    private String getClientIpAddress(HttpServletRequest request) {
        if (trustProxyHeaders) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isEmpty() && !"unknown".equalsIgnoreCase(xForwardedFor)) {
                return xForwardedFor.split(",")[0].trim();
            }

            String xRealIp = request.getHeader("X-Real-IP");
            if (xRealIp != null && !xRealIp.isEmpty() && !"unknown".equalsIgnoreCase(xRealIp)) {
                return xRealIp;
            }
        }

        return request.getRemoteAddr();
    }

    private static class RequestCount {
        private final Deque<Instant> timestamps = new ArrayDeque<>();

        public void addRequest(Instant now) {
            timestamps.addLast(now);
        }

        public void cleanOldEntries(Instant now) {
            Instant oneHourAgo = now.minusSeconds(3600);
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(oneHourAgo)) {
                timestamps.removeFirst();
            }
        }

        public boolean isEmpty() {
            return timestamps.isEmpty();
        }

        public boolean isOlderThan(Instant cutoff) {
            return timestamps.isEmpty() || timestamps.peekLast().isBefore(cutoff);
        }

        public int getMinuteCount(Instant now) {
            Instant oneMinuteAgo = now.minusSeconds(60);
            int count = 0;
            for (Instant ts : timestamps) {
                if (!ts.isBefore(oneMinuteAgo)) {
                    count++;
                }
            }
            return count;
        }

        public int getHourCount() {
            return timestamps.size();
        }
    }
}
