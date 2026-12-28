package com.example.ticketbooking.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class JwtTokenProvider {

    private static final Logger logger = LoggerFactory.getLogger(JwtTokenProvider.class);
    private static final int MIN_HS512_SECRET_BYTES = 64;
    private static final List<String> FORBIDDEN_PROD_SECRET_MARKERS = List.of(
            "change-me", "replace-with", "dev-jwt", "my-super-secret", "default", "example");

    @Value("${app.jwt.secret:}")
    private String jwtSecret;

    @Value("${app.jwt.expiration:86400000}")
    private long jwtExpirationMs;

    @Autowired(required = false)
    private Environment environment;

    private SecretKey signingKey;
    private byte[] signingKeyBytes;
    private final AtomicLong globalRevokedBeforeMs = new AtomicLong(0L);
    private final AtomicLong lastIssuedAtMs = new AtomicLong(0L);

    @PostConstruct
    void initSigningKey() {
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));

        if (jwtSecret == null || jwtSecret.isBlank()) {
            if (isProd) {
                throw new IllegalStateException(
                        "JWT_SECRET must be configured with at least 64 bytes in production profile");
            }
            byte[] randomBytes = new byte[MIN_HS512_SECRET_BYTES];
            new SecureRandom().nextBytes(randomBytes);
            this.signingKeyBytes = randomBytes;
            this.signingKey = Keys.hmacShaKeyFor(randomBytes);
            logger.warn("JWT_SECRET not set; generated an ephemeral 512-bit SecureRandom signing key for this dev session");
            return;
        }

        byte[] providedBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        if (providedBytes.length < MIN_HS512_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.jwt.secret must be at least " + MIN_HS512_SECRET_BYTES + " bytes for HS512");
        }
        if (isProd) {
            String lower = jwtSecret.toLowerCase(Locale.ROOT);
            for (String marker : FORBIDDEN_PROD_SECRET_MARKERS) {
                if (lower.contains(marker)) {
                    throw new IllegalStateException(
                            "app.jwt.secret contains an insecure placeholder value in production profile");
                }
            }
        }
        this.signingKeyBytes = providedBytes;
        this.signingKey = Keys.hmacShaKeyFor(providedBytes);
    }

    private SecretKey getSigningKey() {
        if (signingKey == null) {
            initSigningKey();
        }
        return signingKey;
    }

    /**
     * Derive a domain-separated 256-bit HMAC key (e.g., for signed QR passes) from the active server key.
     */
    public byte[] deriveDomainKey(String domain) {
        if (signingKeyBytes == null) {
            initSigningKey();
        }
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            sha256.update(domain.getBytes(StandardCharsets.UTF_8));
            sha256.update((byte) ':');
            return sha256.digest(signingKeyBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public String generateToken(Authentication authentication) {
        UserDetails userPrincipal = (UserDetails) authentication.getPrincipal();
        int tokenVersion = 0;
        if (userPrincipal instanceof UserDetailsServiceImpl.CustomUserPrincipal custom) {
            tokenVersion = custom.getUser().getSafeTokenVersion();
        }
        return generateTokenFromUsername(userPrincipal.getUsername(), tokenVersion);
    }

    public String generateTokenFromUsername(String username) {
        return generateTokenFromUsername(username, 0);
    }

    public String generateTokenFromUsername(String username, int tokenVersion) {
        long issuedAtMs = nextMonotonicTimestampMs();
        Date issuedAt = new Date(issuedAtMs);
        Date expiryDate = new Date(issuedAtMs + jwtExpirationMs);

        return Jwts.builder()
                .setSubject(username)
                .setIssuedAt(issuedAt)
                .setExpiration(expiryDate)
                .claim("tv", tokenVersion)
                .claim("iat_ms", issuedAtMs)
                .signWith(getSigningKey(), SignatureAlgorithm.HS512)
                .compact();
    }

    /**
     * Immediately revokes all JWTs issued up to and including the current instant.
     */
    public long revokeAllTokens() {
        long cutoff = nextMonotonicTimestampMs();
        globalRevokedBeforeMs.accumulateAndGet(cutoff, Math::max);
        return cutoff;
    }

    private long nextMonotonicTimestampMs() {
        return lastIssuedAtMs.updateAndGet(prev -> Math.max(prev + 1, System.currentTimeMillis()));
    }

    public Claims parseClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public String getUsernameFromToken(String token) {
        return parseClaims(token).getSubject();
    }

    public int getTokenVersionFromClaims(Claims claims) {
        Number tv = claims.get("tv", Number.class);
        return tv != null ? tv.intValue() : 0;
    }

    public boolean isGloballyRevoked(Claims claims) {
        long cutoff = globalRevokedBeforeMs.get();
        if (cutoff == 0L) {
            return false;
        }
        Number iatMs = claims.get("iat_ms", Number.class);
        long tokenIssuedMs = iatMs != null
                ? iatMs.longValue()
                : (claims.getIssuedAt() != null ? claims.getIssuedAt().getTime() : 0L);
        return tokenIssuedMs <= cutoff;
    }

    public Date getExpirationDateFromToken(String token) {
        return parseClaims(token).getExpiration();
    }

    public boolean validateToken(String token) {
        try {
            Claims claims = parseClaims(token);
            if (isGloballyRevoked(claims)) {
                logger.warn("Rejected globally revoked JWT token");
                return false;
            }
            return true;
        } catch (MalformedJwtException ex) {
            logger.error("Invalid JWT token: {}", ex.getMessage());
        } catch (ExpiredJwtException ex) {
            logger.error("JWT token is expired: {}", ex.getMessage());
        } catch (UnsupportedJwtException ex) {
            logger.error("JWT token is unsupported: {}", ex.getMessage());
        } catch (IllegalArgumentException ex) {
            logger.error("JWT claims string is empty: {}", ex.getMessage());
        } catch (Exception ex) {
            logger.error("JWT token validation failed: {}", ex.getMessage());
        }

        return false;
    }

    public boolean isTokenExpired(String token) {
        try {
            Date expiration = getExpirationDateFromToken(token);
            return expiration.before(new Date());
        } catch (Exception ex) {
            logger.error("Error checking token expiration: {}", ex.getMessage());
            return true;
        }
    }

    public long getTokenRemainingTime(String token) {
        try {
            Date expiration = getExpirationDateFromToken(token);
            return expiration.getTime() - System.currentTimeMillis();
        } catch (Exception ex) {
            logger.error("Error getting token remaining time: {}", ex.getMessage());
            return 0;
        }
    }
}
