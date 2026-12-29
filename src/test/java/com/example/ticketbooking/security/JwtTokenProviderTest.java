package com.example.ticketbooking.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenProviderTest {

    private static final String STRONG_SECRET =
            "9f8e7d6c5b4a39281716151413121110a1b2c3d4e5f60718293a4b5c6d7e8f90";

    private JwtTokenProvider buildProvider(String secret, long expirationMs, String... profiles) {
        JwtTokenProvider provider = new JwtTokenProvider();
        MockEnvironment env = new MockEnvironment();
        if (profiles.length > 0) {
            env.setActiveProfiles(profiles);
        }
        ReflectionTestUtils.setField(provider, "environment", env);
        ReflectionTestUtils.setField(provider, "jwtSecret", secret);
        ReflectionTestUtils.setField(provider, "jwtExpirationMs", expirationMs);
        provider.initSigningKey();
        return provider;
    }

    @Test
    void generatesValidatesParsesAndRevokesHs512Tokens() {
        JwtTokenProvider provider = buildProvider(STRONG_SECRET, 3_600_000L);

        String token = provider.generateTokenFromUsername("alogo", 3);
        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUsernameFromToken(token)).isEqualTo("alogo");
        assertThat(provider.isTokenExpired(token)).isFalse();
        assertThat(provider.getTokenRemainingTime(token)).isPositive();

        Claims claims = provider.parseClaims(token);
        assertThat(provider.getTokenVersionFromClaims(claims)).isEqualTo(3);

        // Global revocation invalidates previously issued tokens while allowing new ones
        long cutoff = provider.revokeAllTokens();
        assertThat(cutoff).isPositive();
        assertThat(provider.validateToken(token)).isFalse();

        String freshToken = provider.generateTokenFromUsername("alogo", 4);
        assertThat(provider.validateToken(freshToken)).isTrue();
        assertThat(provider.getTokenVersionFromClaims(provider.parseClaims(freshToken))).isEqualTo(4);
    }

    @Test
    void generatesEphemeralDevKeyWhenSecretIsBlankOutsideProd() {
        JwtTokenProvider provider = buildProvider("", 60_000L);
        String token = provider.generateTokenFromUsername("devfan");
        assertThat(provider.validateToken(token)).isTrue();
        assertThat(provider.getUsernameFromToken(token)).isEqualTo("devfan");
    }

    @Test
    void rejectsShortOrTamperedTokensAndShortSecrets() {
        JwtTokenProvider provider = buildProvider(STRONG_SECRET, 60_000L);
        String valid = provider.generateTokenFromUsername("fan1");
        assertThat(provider.validateToken(valid + "tampered")).isFalse();
        assertThat(provider.validateToken("not.a.jwt")).isFalse();
        assertThat(provider.validateToken("")).isFalse();
        assertThat(provider.isTokenExpired("invalid")).isTrue();
        assertThat(provider.getTokenRemainingTime("invalid")).isZero();

        assertThatThrownBy(() -> buildProvider("too-short-secret", 60_000L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("64 bytes");
    }

    @Test
    void derivesDistinctDomainSeparatedKeys() {
        JwtTokenProvider provider = buildProvider(STRONG_SECRET, 60_000L);
        byte[] qrKey = provider.deriveDomainKey("qr-pass-v1");
        byte[] webhookKey = provider.deriveDomainKey("webhook-v1");

        assertThat(qrKey).hasSize(32);
        assertThat(webhookKey).hasSize(32);
        assertThat(qrKey).isNotEqualTo(webhookKey);
        assertThat(qrKey).isEqualTo(provider.deriveDomainKey("qr-pass-v1"));
    }
}
