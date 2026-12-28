package com.example.ticketbooking.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtTokenProvider tokenProvider;
    private final UserDetailsServiceImpl userDetailsService;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider, UserDetailsServiceImpl userDetailsService) {
        this.tokenProvider = tokenProvider;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(
            @org.springframework.lang.NonNull HttpServletRequest request,
            @org.springframework.lang.NonNull HttpServletResponse response,
            @org.springframework.lang.NonNull FilterChain filterChain) throws ServletException, IOException {

        String requestPath = request.getRequestURI();
        String jwt = getJwtFromRequest(request);

        if (StringUtils.hasText(jwt)) {
            if (!tokenProvider.validateToken(jwt)) {
                logger.warn("Invalid or revoked JWT token for request: {}", requestPath);
                SecurityContextHolder.clearContext();
                handleAuthenticationError(response, "Invalid or expired token");
                return;
            }

            try {
                Claims claims = tokenProvider.parseClaims(jwt);
                if (tokenProvider.isGloballyRevoked(claims)) {
                    logger.warn("Globally revoked JWT rejected for request: {}", requestPath);
                    SecurityContextHolder.clearContext();
                    handleAuthenticationError(response, "Token has been revoked");
                    return;
                }

                String username = claims.getSubject();
                UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                if (userDetails instanceof UserDetailsServiceImpl.CustomUserPrincipal custom) {
                    int tokenVersion = tokenProvider.getTokenVersionFromClaims(claims);
                    int currentVersion = custom.getUser().getSafeTokenVersion();
                    if (tokenVersion != currentVersion) {
                        logger.warn("Stale tokenVersion={} (current={}) rejected for user {} on {}",
                                tokenVersion, currentVersion, username, requestPath);
                        SecurityContextHolder.clearContext();
                        handleAuthenticationError(response, "Token has been revoked");
                        return;
                    }
                }

                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                        userDetails,
                        null,
                        userDetails.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (UsernameNotFoundException ex) {
                logger.warn("JWT references non-existent user on {}", requestPath);
                SecurityContextHolder.clearContext();
                handleAuthenticationError(response, "User not found");
                return;
            } catch (Exception ex) {
                logger.error("Could not set user authentication in security context for request: {}", requestPath, ex);
                SecurityContextHolder.clearContext();
                handleAuthenticationError(response, "Authentication failed");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }

    private void handleAuthenticationError(HttpServletResponse response, String message) throws IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);

        String jsonResponse = String.format(
                "{\"error\": \"Unauthorized\", \"message\": \"%s\", \"status\": 401}",
                message);

        response.getWriter().write(jsonResponse);
        response.getWriter().flush();
    }
}
