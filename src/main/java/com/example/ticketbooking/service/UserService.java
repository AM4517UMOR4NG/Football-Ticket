package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.UserRegistrationDTO;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.security.PasswordValidationService;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordValidationService passwordValidationService;
    private final Environment environment;

    @Value("${app.seed.default-users:true}")
    private boolean seedDefaultUsers;

    @Value("${app.seed.admin.username:Alogo12}")
    private String defaultAdminUsername;

    @Value("${app.seed.admin.password:Alogo.situ24}")
    private String defaultAdminPassword;

    @Value("${app.seed.cashier.username:cashier1}")
    private String defaultCashierUsername;

    @Value("${app.seed.cashier.password:Alogo.situ24}")
    private String defaultCashierPassword;

    private static final String DEFAULT_ROLE = "USER";

    public User registerUser(UserRegistrationDTO registrationDTO) {
        validateUserRegistration(registrationDTO);
        validatePassword(registrationDTO.password());

        // Always enforce USER role for public registration (prevent privilege escalation)
        User user = createUserWithRole(registrationDTO, DEFAULT_ROLE);
        return userRepository.save(user);
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public User updateUser(User user) {
        return userRepository.save(user);
    }

    public boolean changePassword(String username, String currentPassword, String newPassword) {
        Optional<User> userOpt = userRepository.findByUsername(username);
        if (userOpt.isEmpty()) {
            return false;
        }

        User user = userOpt.get();
        if (user.getPassword() == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            return false;
        }

        validatePassword(newPassword);
        user.setPassword(passwordEncoder.encode(newPassword));
        // Increment token version to immediately revoke all previously issued JWTs for this user
        user.setTokenVersion(user.getSafeTokenVersion() + 1);
        userRepository.save(user);
        return true;
    }

    public Long getUserBookingCount(Long userId) {
        return (long) bookingRepository.findByUser_Id(userId).size();
    }

    public Long getUserActiveBookingCount(Long userId) {
        return bookingRepository.findByUser_Id(userId).stream()
                .filter(booking -> booking.getStatus() == Booking.BookingStatus.CONFIRMED ||
                        booking.getStatus() == Booking.BookingStatus.PENDING)
                .count();
    }

    public Double getUserTotalSpent(Long userId) {
        return bookingRepository.findByUser_Id(userId).stream()
                .filter(booking -> booking.getStatus() == Booking.BookingStatus.CONFIRMED ||
                        booking.getStatus() == Booking.BookingStatus.COMPLETED)
                .filter(booking -> booking.getTotalAmount() != null)
                .mapToDouble(booking -> booking.getTotalAmount().doubleValue())
                .sum();
    }

    @PostConstruct
    public void initDefaultAdmin() {
        // Never seed default privileged accounts in production profile or when explicitly disabled
        if (!seedDefaultUsers || environment.acceptsProfiles(Profiles.of("prod"))) {
            log.info("Skipping default dev account seeding (seedDefaultUsers={}, prodProfile={})",
                    seedDefaultUsers, environment.acceptsProfiles(Profiles.of("prod")));
            return;
        }
        createDefaultAdminIfNotExists();
        createDefaultCashierIfNotExists();
    }

    private void validateUserRegistration(UserRegistrationDTO registrationDTO) {
        if (userRepository.findByUsername(registrationDTO.username()).isPresent()) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (userRepository.findByEmail(registrationDTO.email()).isPresent()) {
            throw new IllegalArgumentException("Email already registered");
        }
    }

    private void validatePassword(String password) {
        PasswordValidationService.PasswordValidationResult passwordValidation = passwordValidationService
                .validatePassword(password);
        if (!passwordValidation.isValid()) {
            throw new IllegalArgumentException("Password validation failed: " + passwordValidation.getErrorMessage());
        }
    }

    private User createUserWithRole(UserRegistrationDTO registrationDTO, String role) {
        User user = new User();
        user.setUsername(registrationDTO.username());
        user.setEmail(registrationDTO.email());
        user.setPassword(passwordEncoder.encode(registrationDTO.password()));
        user.setFullName(registrationDTO.fullName());
        user.setPhone(registrationDTO.phoneNumber());
        user.setRole(role);
        user.setTokenVersion(0);

        return user;
    }

    private void createDefaultAdminIfNotExists() {
        if (defaultAdminUsername == null || defaultAdminUsername.isBlank()
                || defaultAdminPassword == null || defaultAdminPassword.isBlank()) {
            return;
        }
        if (userRepository.findByUsername(defaultAdminUsername).isEmpty()) {
            UserRegistrationDTO adminDto = new UserRegistrationDTO(
                    defaultAdminUsername,
                    defaultAdminUsername.toLowerCase() + "@example.com",
                    defaultAdminPassword,
                    "Alogo Situmorang",
                    "081234567812",
                    "ADMIN");

            if (isPasswordValid(adminDto.password())) {
                User admin = createUserWithRole(adminDto, "ADMIN");
                userRepository.save(admin);
                log.info("Default development admin '{}' created", defaultAdminUsername);
            } else {
                log.error("Failed to create default admin: invalid password");
            }
        }
    }

    private void createDefaultCashierIfNotExists() {
        if (defaultCashierUsername == null || defaultCashierUsername.isBlank()
                || defaultCashierPassword == null || defaultCashierPassword.isBlank()) {
            return;
        }
        if (userRepository.findByUsername(defaultCashierUsername).isEmpty()) {
            UserRegistrationDTO cashierDto = new UserRegistrationDTO(
                    defaultCashierUsername,
                    defaultCashierUsername.toLowerCase() + "@example.com",
                    defaultCashierPassword,
                    "Kasir Satu",
                    "081234567891",
                    "CASHIER");

            if (isPasswordValid(cashierDto.password())) {
                User cashier = createUserWithRole(cashierDto, "CASHIER");
                userRepository.save(cashier);
                log.info("Default development cashier '{}' created", defaultCashierUsername);
            } else {
                log.error("Failed to create default cashier: invalid password");
            }
        }
    }

    private boolean isPasswordValid(String password) {
        PasswordValidationService.PasswordValidationResult validation = passwordValidationService
                .validatePassword(password);
        return validation.isValid();
    }

    public User getCurrentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new IllegalStateException("No authenticated user found");
        }
        Object principal = authentication.getPrincipal();
        String username;
        if (principal instanceof UserDetails) {
            username = ((UserDetails) principal).getUsername();
        } else {
            username = principal.toString();
        }
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("Current user not found"));
    }
}