package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.UserRegistrationDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.PasswordValidationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PasswordValidationService passwordValidationService;

    @Mock
    private Environment environment;

    @InjectMocks
    private UserService userService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private PasswordValidationService.PasswordValidationResult validPasswordResult() {
        return new PasswordValidationService.PasswordValidationResult();
    }

    private PasswordValidationService.PasswordValidationResult invalidPasswordResult(String msg) {
        PasswordValidationService.PasswordValidationResult res =
                new PasswordValidationService.PasswordValidationResult();
        res.addError(msg);
        return res;
    }

    @Test
    void registerUserEnforcesUserRoleEvenWhenAdminRequested() {
        UserRegistrationDTO dto = new UserRegistrationDTO(
                "newfan", "newfan@example.com", "StrongPass!123", "New Fan", "0812345678", "ADMIN");

        when(userRepository.findByUsername("newfan")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("newfan@example.com")).thenReturn(Optional.empty());
        when(passwordValidationService.validatePassword("StrongPass!123"))
                .thenReturn(validPasswordResult());
        when(passwordEncoder.encode("StrongPass!123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User saved = userService.registerUser(dto);

        assertEquals("USER", saved.getRole());
        assertEquals("$2a$encoded", saved.getPassword());
        assertEquals(0, saved.getSafeTokenVersion());
    }

    @Test
    void registerUserRejectsDuplicateUsernameOrEmailOrWeakPassword() {
        UserRegistrationDTO dto = new UserRegistrationDTO(
                "taken", "taken@example.com", "weak", "Taken User", "0812", "USER");

        when(userRepository.findByUsername("taken")).thenReturn(Optional.of(new User()));
        assertThrows(IllegalArgumentException.class, () -> userService.registerUser(dto));

        when(userRepository.findByUsername("taken")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("taken@example.com")).thenReturn(Optional.of(new User()));
        assertThrows(IllegalArgumentException.class, () -> userService.registerUser(dto));

        when(userRepository.findByEmail("taken@example.com")).thenReturn(Optional.empty());
        when(passwordValidationService.validatePassword("weak"))
                .thenReturn(invalidPasswordResult("Too short"));
        assertThrows(IllegalArgumentException.class, () -> userService.registerUser(dto));
    }

    @Test
    void changePasswordIncrementsTokenVersionAndRejectsWrongCurrentPassword() {
        User user = new User();
        user.setUsername("alice");
        user.setPassword("$2a$old");
        user.setTokenVersion(2);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "$2a$old")).thenReturn(false);

        assertFalse(userService.changePassword("alice", "wrong", "NewStrong!123"));
        assertEquals(2, user.getSafeTokenVersion());

        when(passwordEncoder.matches("OldPass!123", "$2a$old")).thenReturn(true);
        when(passwordValidationService.validatePassword("NewStrong!123"))
                .thenReturn(validPasswordResult());
        when(passwordEncoder.encode("NewStrong!123")).thenReturn("$2a$new");

        assertTrue(userService.changePassword("alice", "OldPass!123", "NewStrong!123"));
        assertEquals("$2a$new", user.getPassword());
        assertEquals(3, user.getSafeTokenVersion());
        verify(userRepository).save(user);
    }

    @Test
    void bookingMetricsCalculateCountsAndCompletedOrConfirmedRevenue() {
        Booking confirmed = new Booking();
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);
        confirmed.setTotalAmount(new BigDecimal("300000"));

        Booking pending = new Booking();
        pending.setStatus(Booking.BookingStatus.PENDING);
        pending.setTotalAmount(new BigDecimal("150000"));

        Booking completed = new Booking();
        completed.setStatus(Booking.BookingStatus.COMPLETED);
        completed.setTotalAmount(new BigDecimal("200000"));

        Booking cancelled = new Booking();
        cancelled.setStatus(Booking.BookingStatus.CANCELLED);
        cancelled.setTotalAmount(new BigDecimal("999999"));

        when(bookingRepository.findByUser_Id(5L)).thenReturn(List.of(confirmed, pending, completed, cancelled));

        assertEquals(4L, userService.getUserBookingCount(5L));
        assertEquals(2L, userService.getUserActiveBookingCount(5L));
        assertEquals(500000.0, userService.getUserTotalSpent(5L));
    }

    @Test
    void initDefaultAdminSkipsInProductionProfile() {
        ReflectionTestUtils.setField(userService, "seedDefaultUsers", true);
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(true);

        userService.initDefaultAdmin();

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void getCurrentUserResolvesAuthenticatedPrincipalAndThrowsWhenAnonymous() {
        assertThrows(IllegalStateException.class, () -> userService.getCurrentUser());

        User user = new User();
        user.setId(9L);
        user.setUsername("member9");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("member9", null, List.of()));
        when(userRepository.findByUsername("member9")).thenReturn(Optional.of(user));

        assertEquals(9L, userService.getCurrentUser().getId());
    }
}
