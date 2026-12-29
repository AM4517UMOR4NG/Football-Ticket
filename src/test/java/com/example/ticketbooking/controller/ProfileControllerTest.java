package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.UserProfileDTO;
import com.example.ticketbooking.dto.UserUpdateDTO;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.SecurityAuditService;
import com.example.ticketbooking.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTest {

    @Mock
    private UserService userService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private ProfileController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private User authUser() {
        User u = new User();
        u.setId(5L);
        u.setUsername("alice");
        u.setEmail("alice@example.com");
        u.setFullName("Alice");
        u.setRole("USER");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, List.of()));
        return u;
    }

    @Test
    void getAndUpdateProfileRequireAuthValidateEmailAndPersist() {
        assertEquals(401, controller.getCurrentUserProfile().getStatusCode().value());

        User user = authUser();
        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));

        ResponseEntity<?> getRes = controller.getCurrentUserProfile();
        assertEquals(200, getRes.getStatusCode().value());
        assertInstanceOf(UserProfileDTO.class, getRes.getBody());

        UserUpdateDTO invalidEmail = new UserUpdateDTO("Alice", "bad-email", "0812", "Jakarta");
        assertEquals(400, controller.updateUserProfile(invalidEmail).getStatusCode().value());

        UserUpdateDTO valid = new UserUpdateDTO("Alice Updated", "alice2@example.com", "08123", "Bandung");
        when(userRepository.findByEmail("alice2@example.com")).thenReturn(Optional.empty());
        when(userService.updateUser(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseEntity<?> putRes = controller.updateUserProfile(valid);
        assertEquals(200, putRes.getStatusCode().value());
        assertEquals("Alice Updated", user.getFullName());
        assertEquals("alice2@example.com", user.getEmail());
    }

    @Test
    void changePasswordStatsAndPageForwardsWork() {
        User user = authUser();
        assertEquals(400, controller.changePassword(Map.of("currentPassword", "old")).getStatusCode().value());

        when(userService.changePassword("alice", "Old!1234", "New!5678")).thenReturn(true);
        ResponseEntity<?> ok = controller.changePassword(Map.of(
                "currentPassword", "Old!1234", "newPassword", "New!5678"));
        assertEquals(200, ok.getStatusCode().value());
        verify(securityAuditService).logPasswordChanged("alice");

        when(userService.changePassword("alice", "wrong", "New!5678")).thenReturn(false);
        assertEquals(400, controller.changePassword(Map.of(
                "currentPassword", "wrong", "newPassword", "New!5678")).getStatusCode().value());

        when(userService.findByUsername("alice")).thenReturn(Optional.of(user));
        when(userService.getUserBookingCount(5L)).thenReturn(3L);
        when(userService.getUserActiveBookingCount(5L)).thenReturn(1L);
        when(userService.getUserTotalSpent(5L)).thenReturn(300000.0);

        ResponseEntity<?> stats = controller.getUserStats();
        assertEquals(200, stats.getStatusCode().value());
        assertEquals(3L, ((Map<?, ?>) stats.getBody()).get("totalBookings"));

        assertEquals("forward:/profile.html", controller.getUserProfilePage().getViewName());
        assertEquals("forward:/admin-profile.html", controller.getAdminProfilePage().getViewName());
    }
}
