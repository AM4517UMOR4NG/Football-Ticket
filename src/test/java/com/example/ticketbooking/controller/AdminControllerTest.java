package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.AdminProfileDTO;
import com.example.ticketbooking.dto.AdminUpdateDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.JwtTokenProvider;
import com.example.ticketbooking.security.SecurityAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private AdminController adminController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of()));
    }

    @Test
    void getAdminProfileReturns401Unauthenticated403NonAdminAnd200Admin() {
        assertEquals(401, adminController.getAdminProfile().getStatusCode().value());

        authenticateAs("regular");
        User regular = new User();
        regular.setId(2L);
        regular.setUsername("regular");
        regular.setRole("USER");
        when(userRepository.findByUsername("regular")).thenReturn(Optional.of(regular));
        assertEquals(403, adminController.getAdminProfile().getStatusCode().value());

        authenticateAs("admin1");
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin1");
        admin.setEmail("admin@example.com");
        admin.setFullName("Admin One");
        admin.setRole("ADMIN");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(admin));
        when(userRepository.count()).thenReturn(10L);
        when(eventRepository.countByStatus(Event.EventStatus.ACTIVE)).thenReturn(4L);
        when(eventRepository.count()).thenReturn(5L);
        when(bookingRepository.findAll()).thenReturn(List.of());
        when(bookingRepository.count()).thenReturn(3L);

        ResponseEntity<?> res = adminController.getAdminProfile();
        assertEquals(200, res.getStatusCode().value());
        AdminProfileDTO dto = assertInstanceOf(AdminProfileDTO.class, res.getBody());
        assertEquals("admin1", dto.getUsername());
        assertEquals(10L, dto.getTotalUsers());
    }

    @Test
    void updateAdminProfileValidatesEmailAndPersistsChanges() {
        authenticateAs("admin1");
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin1");
        admin.setEmail("old@example.com");
        admin.setRole("ADMIN");

        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(admin));

        AdminUpdateDTO badEmail = new AdminUpdateDTO();
        badEmail.setEmail("invalid-email");
        assertEquals(400, adminController.updateAdminProfile(badEmail).getStatusCode().value());

        AdminUpdateDTO valid = new AdminUpdateDTO();
        valid.setFullName("  Updated Admin  ");
        valid.setEmail("new@example.com");
        valid.setPhone(" 08123 ");
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.findAll()).thenReturn(List.of());

        ResponseEntity<?> res = adminController.updateAdminProfile(valid);
        assertEquals(200, res.getStatusCode().value());
        assertEquals("Updated Admin", admin.getFullName());
        assertEquals("new@example.com", admin.getEmail());
        assertEquals("08123", admin.getPhone());
    }

    @Test
    void getSystemStatsAndSearchUsersWork() {
        authenticateAs("admin1");
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin1");
        admin.setRole("ADMIN");

        Booking confirmed = new Booking();
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);
        confirmed.setTotalAmount(new BigDecimal("450000"));

        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(admin));
        when(userRepository.count()).thenReturn(5L);
        when(userRepository.countByRole("USER")).thenReturn(2L);
        when(userRepository.countByRole("CASHIER")).thenReturn(2L);
        when(userRepository.countByRole("ADMIN")).thenReturn(1L);
        when(bookingRepository.findAll()).thenReturn(List.of(confirmed));
        when(securityAuditService.isMaintenanceMode()).thenReturn(true);

        ResponseEntity<?> statsRes = adminController.getSystemStats();
        assertEquals(200, statsRes.getStatusCode().value());
        Map<?, ?> stats = assertInstanceOf(Map.class, statsRes.getBody());
        assertEquals(450000.0, stats.get("totalRevenue"));
        assertEquals(2L, stats.get("activeUsers"));
        assertEquals(2L, stats.get("cashierUsers"));
        assertEquals(1L, stats.get("adminUsers"));
        assertEquals(true, stats.get("maintenanceMode"));
        assertEquals("Maintenance", stats.get("systemStatus"));

        when(userRepository.findByUsernameContainingIgnoreCaseOrEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase("fan"))
                .thenReturn(List.of(admin));
        ResponseEntity<?> searchRes = adminController.searchUsers("fan");
        assertEquals(200, searchRes.getStatusCode().value());
        assertEquals(1, ((List<?>) searchRes.getBody()).size());
    }

    @Test
    void maintenanceToggleAuditLogsAndForceLogoutAllWork() {
        authenticateAs("admin1");
        assertEquals(400, adminController.toggleMaintenanceMode(null).getStatusCode().value());

        ResponseEntity<?> toggleRes = adminController.toggleMaintenanceMode(Map.of("enabled", true));
        assertEquals(200, toggleRes.getStatusCode().value());
        Map<?, ?> toggleBody = assertInstanceOf(Map.class, toggleRes.getBody());
        assertEquals("Maintenance", toggleBody.get("systemStatus"));
        verify(securityAuditService).setMaintenanceMode(true, "admin1");

        when(securityAuditService.getRecentAuditLogs()).thenReturn(List.of());
        assertEquals(200, adminController.getAuditLogs().getStatusCode().value());

        when(jwtTokenProvider.revokeAllTokens()).thenReturn(123456789L);
        when(userRepository.count()).thenReturn(12L);
        ResponseEntity<?> logoutRes = adminController.forceLogoutAll();
        assertEquals(200, logoutRes.getStatusCode().value());
        verify(securityAuditService).logAdminSecurityAction(eq("FORCE_LOGOUT_ALL"), eq("admin1"), anyString());
    }
}
