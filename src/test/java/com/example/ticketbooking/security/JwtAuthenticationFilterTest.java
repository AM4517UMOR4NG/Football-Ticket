package com.example.ticketbooking.security;

import com.example.ticketbooking.entity.User;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String TEST_SECRET =
            "unit-test-hs512-secret-key-with-at-least-64-bytes-of-material-1234567890";

    private JwtTokenProvider tokenProvider;

    @Mock
    private UserDetailsServiceImpl userDetailsService;

    @Mock
    private FilterChain filterChain;

    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", TEST_SECRET);
        ReflectionTestUtils.setField(tokenProvider, "jwtExpirationMs", 60_000L);
        filter = new JwtAuthenticationFilter(tokenProvider, userDetailsService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passesThroughWhenNoAuthorizationHeaderPresent() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/events");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void authenticatesValidBearerTokenWithMatchingTokenVersion() throws Exception {
        User user = new User();
        user.setId(4L);
        user.setUsername("alice");
        user.setRole("USER");
        user.setTokenVersion(1);

        String jwt = tokenProvider.generateTokenFromUsername("alice", 1);
        when(userDetailsService.loadUserByUsername("alice"))
                .thenReturn(new UserDetailsServiceImpl.CustomUserPrincipal(user));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/bookings/user");
        request.addHeader("Authorization", "Bearer " + jwt);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("alice", SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Test
    void rejectsStaleTokenVersionWith401() throws Exception {
        User user = new User();
        user.setId(4L);
        user.setUsername("alice");
        user.setRole("USER");
        user.setTokenVersion(2);

        String staleJwt = tokenProvider.generateTokenFromUsername("alice", 1);
        when(userDetailsService.loadUserByUsername("alice"))
                .thenReturn(new UserDetailsServiceImpl.CustomUserPrincipal(user));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profile");
        request.addHeader("Authorization", "Bearer " + staleJwt);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Token has been revoked"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void rejectsInvalidAndGloballyRevokedAndUnknownUserTokens() throws Exception {
        MockHttpServletRequest badReq = new MockHttpServletRequest("GET", "/api/profile");
        badReq.addHeader("Authorization", "Bearer not.a.jwt");
        MockHttpServletResponse badRes = new MockHttpServletResponse();
        filter.doFilter(badReq, badRes, filterChain);
        assertEquals(401, badRes.getStatus());

        String revokedJwt = tokenProvider.generateTokenFromUsername("bob", 0);
        tokenProvider.revokeAllTokens();
        MockHttpServletRequest revReq = new MockHttpServletRequest("GET", "/api/profile");
        revReq.addHeader("Authorization", "Bearer " + revokedJwt);
        MockHttpServletResponse revRes = new MockHttpServletResponse();
        filter.doFilter(revReq, revRes, filterChain);
        assertEquals(401, revRes.getStatus());

        String ghostJwt = tokenProvider.generateTokenFromUsername("ghost", 0);
        when(userDetailsService.loadUserByUsername("ghost"))
                .thenThrow(new UsernameNotFoundException("ghost"));
        MockHttpServletRequest ghostReq = new MockHttpServletRequest("GET", "/api/profile");
        ghostReq.addHeader("Authorization", "Bearer " + ghostJwt);
        MockHttpServletResponse ghostRes = new MockHttpServletResponse();
        filter.doFilter(ghostReq, ghostRes, filterChain);
        assertEquals(401, ghostRes.getStatus());
        assertTrue(ghostRes.getContentAsString().contains("User not found"));
    }
}
