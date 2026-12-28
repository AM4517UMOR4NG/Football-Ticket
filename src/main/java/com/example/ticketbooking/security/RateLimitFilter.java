package com.example.ticketbooking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(RateLimitFilter.class);

    private final Map<String, RequestCount> requestCounts = new ConcurrentHashMap<>();

    @Value("${app.rate-limit.max-requests-per-minute:10}")
    private int maxRequestsPerMinute;

    @Value("${app.rate-limit.max-requests-per-hour:100}")
    private int maxRequestsPerHour;

    @Value("${app.security.trust-proxy-headers:false}")
    private boolean trustProxyHeaders;

    @Override
    protected void doFilterInternal(
            @org.springframework.lang.NonNull HttpServletRequest request,
            @org.springframework.lang.NonNull HttpServletResponse response,
            @org.springframework.lang.NonNull FilterChain filterChain) throws ServletException, IOException {

        String clientIp = getClientIpAddress(request);
        String requestPath = request.getRequestURI();

        if (isAuthenticationEndpoint(requestPath)) {
            if (isRateLimitExceeded(clientIp)) {
                logger.warn("Rate limit exceeded for IP: {}", clientIp);
                response.setContentType("application/json");
                response.setCharacterEncoding("UTF-8");
                response.setStatus(429);
                response.getWriter().write(
                        "{\"error\":\"Rate limit exceeded\",\"message\":\"Too many requests. Please try again later.\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    public void reset() {
        requestCounts.clear();
    }

    private boolean isAuthenticationEndpoint(String path) {
        return "/api/auth/login".equals(path) ||
                "/api/auth/register".equals(path) ||
                "/api/auth/google".equals(path);
    }

    private boolean isRateLimitExceeded(String clientIp) {
        Instant now = Instant.now();
        RequestCount count = requestCounts.computeIfAbsent(clientIp, k -> new RequestCount());

        synchronized (count) {
            count.cleanOldEntries(now);

            if (count.getMinuteCount(now) >= maxRequestsPerMinute ||
                    count.getHourCount() >= maxRequestsPerHour) {
                return true;
            }

            count.addRequest(now);
            return false;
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
