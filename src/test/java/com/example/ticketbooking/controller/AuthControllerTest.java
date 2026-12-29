package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.GoogleAuthRequest;
import com.example.ticketbooking.dto.LoginRequest;
import com.example.ticketbooking.dto.LoginResponse;
import com.example.ticketbooking.dto.UserRegistrationDTO;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.JwtTokenProvider;
import com.example.ticketbooking.security.SecurityAuditService;
import com.example.ticketbooking.security.UserDetailsServiceImpl;
import com.example.ticketbooking.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private UserService userService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private AuthController authController;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authController, "googleClientId", "");
        ReflectionTestUtils.setField(authController, "trustProxyHeaders", false);
    }

    @Test
    void registerUserHandlesSuccessAndValidationFailure() {
        UserRegistrationDTO dto = new UserRegistrationDTO(
                "fan1", "fan1@example.com", "StrongPass!1", "Fan One", "08123", "USER");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.1");

        ResponseEntity<?> ok = authController.registerUser(dto, req);
        assertEquals(200, ok.getStatusCode().value());
        verify(securityAuditService).logRegistrationAttempt("fan1", "fan1@example.com", "10.0.0.1", true);

        doThrow(new IllegalArgumentException("Username already exists")).when(userService).registerUser(dto);
        ResponseEntity<?> bad = authController.registerUser(dto, req);
        assertEquals(400, bad.getStatusCode().value());
    }

    @Test
    void verifyTokenReturnsSafeUserMapOr401() {
        assertEquals(401, authController.verifyToken(null).getStatusCode().value());

        User user = new User();
        user.setId(3L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setFullName("Alice");
        user.setRole("USER");

        UserDetailsServiceImpl.CustomUserPrincipal principal =
                new UserDetailsServiceImpl.CustomUserPrincipal(user);
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));

        ResponseEntity<?> res = authController.verifyToken(auth);
        assertEquals(200, res.getStatusCode().value());
        Map<?, ?> body = assertInstanceOf(Map.class, res.getBody());
        assertEquals("alice", body.get("username"));
        assertFalse(body.containsKey("password"));
    }

    @Test
    void loginHandlesBlockedIpSuccessAndBadCredentials() {
        LoginRequest reqBody = new LoginRequest("alice", "StrongPass!1");
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("192.168.1.5");

        when(securityAuditService.isIpBlocked("192.168.1.5")).thenReturn(true);
        assertEquals(429, authController.authenticateUser(reqBody, req).getStatusCode().value());

        when(securityAuditService.isIpBlocked("192.168.1.5")).thenReturn(false);
        Authentication auth = mock(Authentication.class);
        User user = new User();
        user.setId(3L);
        user.setUsername("alice");
        user.setEmail("alice@example.com");
        user.setFullName("Alice");
        user.setRole("USER");

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(jwtTokenProvider.generateToken(auth)).thenReturn("jwt-token-123");
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));

        ResponseEntity<?> okRes = authController.authenticateUser(reqBody, req);
        assertEquals(200, okRes.getStatusCode().value());
        LoginResponse loginResponse = assertInstanceOf(LoginResponse.class, okRes.getBody());
        assertEquals("jwt-token-123", loginResponse.getAccessToken());

        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        assertEquals(401, authController.authenticateUser(reqBody, req).getStatusCode().value());
    }

    @Test
    void googleEndpointsValidateConfigurationAndPreventAccountTakeover() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        assertEquals(503, authController.authenticateWithGoogle(new GoogleAuthRequest("tok"), req)
                .getStatusCode().value());

        ReflectionTestUtils.setField(authController, "googleClientId", "test-client-id");
        assertEquals(200, authController.getGoogleClientId().getStatusCode().value());
        assertEquals(400, authController.authenticateWithGoogle(new GoogleAuthRequest(""), req)
                .getStatusCode().value());

        User admin = new User();
        admin.setRole("ADMIN");
        when(userRepository.findByGoogleId("g-admin")).thenReturn(Optional.of(admin));
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class,
                () -> authController.findOrCreateGoogleUser("g-admin", "admin@example.com", "Admin"));
        assertEquals(403, forbidden.getStatusCode().value());

        User passwordUser = new User();
        passwordUser.setRole("USER");
        passwordUser.setPassword("$2a$hashed");
        when(userRepository.findByGoogleId("g-new")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("taken@example.com")).thenReturn(Optional.of(passwordUser));
        ResponseStatusException conflict = assertThrows(ResponseStatusException.class,
                () -> authController.findOrCreateGoogleUser("g-new", "taken@example.com", "Taken"));
        assertEquals(409, conflict.getStatusCode().value());

        when(userRepository.findByGoogleId("g-fresh-999")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("fresh@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User created = authController.findOrCreateGoogleUser("g-fresh-999", "fresh@example.com", "Fresh Fan");
        assertEquals("USER", created.getRole());
        assertEquals("g-fresh-999", created.getGoogleId());
        assertNull(created.getPassword());
    }
}
