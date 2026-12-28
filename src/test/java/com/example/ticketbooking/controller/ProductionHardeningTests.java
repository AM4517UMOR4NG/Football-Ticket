package com.example.ticketbooking.controller;

import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.JwtTokenProvider;
import com.example.ticketbooking.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class ProductionHardeningTests {

    @Autowired
    private AuthController authController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void googleOAuthBlocksPreAccountTakeoverAndPrivilegedStaffAutoLink() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String victimEmail = "victim_" + suffix + "@example.com";

        // Pre-existing password-based account
        User localUser = new User();
        localUser.setUsername("local_" + suffix);
        localUser.setEmail(victimEmail);
        localUser.setPassword(passwordEncoder.encode("Strong#Pass92"));
        localUser.setFullName("Local User");
        localUser.setRole("USER");
        userRepository.save(localUser);

        // Google sign-in with matching email must NOT silently auto-link onto a password account (409 Conflict)
        assertThatThrownBy(() -> authController.findOrCreateGoogleUser("gid-" + suffix, victimEmail, "Victim"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);

        // Google sign-in matching seeded ADMIN email must be rejected with 403 Forbidden
        User admin = userRepository.findByUsername("Alogo12").orElseThrow();
        assertThatThrownBy(() -> authController.findOrCreateGoogleUser("gid-admin-" + suffix, admin.getEmail(), "Fake Admin"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Brand new Google user is still provisioned cleanly with USER role
        String freshEmail = "googleonly_" + suffix + "@example.com";
        User created = authController.findOrCreateGoogleUser("gid-new-" + suffix, freshEmail, "Google Fan");
        assertThat(created.getRole()).isEqualTo("USER");
        assertThat(created.getGoogleId()).isEqualTo("gid-new-" + suffix);
    }

    @Test
    void prodProfileRejectsMissingOrPlaceholderJwtSecrets() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");

        // Blank secret in prod -> fail fast
        JwtTokenProvider blankProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(blankProvider, "environment", prodEnv);
        ReflectionTestUtils.setField(blankProvider, "jwtSecret", "");
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(blankProvider, "initSigningKey"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        // Placeholder secret in prod -> fail fast
        JwtTokenProvider placeholderProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(placeholderProvider, "environment", prodEnv);
        ReflectionTestUtils.setField(placeholderProvider, "jwtSecret",
                "replace-with-a-strong-random-secret-key-at-least-64-characters-long");
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(placeholderProvider, "initSigningKey"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("placeholder");

        // Strong 64+ byte production secret -> accepted cleanly
        JwtTokenProvider strongProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(strongProvider, "environment", prodEnv);
        ReflectionTestUtils.setField(strongProvider, "jwtSecret",
                "9f8e7d6c5b4a39281716151413121110a1b2c3d4e5f60718293a4b5c6d7e8f90");
        ReflectionTestUtils.setField(strongProvider, "jwtExpirationMs", 86400000L);
        ReflectionTestUtils.invokeMethod(strongProvider, "initSigningKey");
        String token = strongProvider.generateTokenFromUsername("produser", 1);
        assertThat(strongProvider.validateToken(token)).isTrue();
    }

    @Test
    void prodProfileNeverSeedsDefaultAdminOrCashier() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        UserRepository mockRepo = org.mockito.Mockito.mock(UserRepository.class);
        UserService prodUserService = new UserService(mockRepo, null, passwordEncoder, null, prodEnv);
        ReflectionTestUtils.setField(prodUserService, "seedDefaultUsers", true);
        ReflectionTestUtils.setField(prodUserService, "defaultAdminUsername", "Alogo12");
        ReflectionTestUtils.setField(prodUserService, "defaultAdminPassword", "Alogo.situ24");

        prodUserService.initDefaultAdmin();

        org.mockito.Mockito.verifyNoInteractions(mockRepo);
    }
}
