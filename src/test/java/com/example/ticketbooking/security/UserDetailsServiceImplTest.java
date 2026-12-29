package com.example.ticketbooking.security;

import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserDetailsServiceImplTest {

    @Mock
    private UserRepository userRepository;

    private UserDetailsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserDetailsServiceImpl();
        ReflectionTestUtils.setField(service, "userRepository", userRepository);
    }

    @Test
    void mapsRolesToSpringSecurityAuthoritiesSafely() {
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setPassword("hashed");
        admin.setRole("admin");

        User cashier = new User();
        cashier.setId(2L);
        cashier.setUsername("cashier");
        cashier.setRole("CASHIER");

        User unknownRole = new User();
        unknownRole.setId(3L);
        unknownRole.setUsername("fan");
        unknownRole.setRole("SUPERUSER_UNKNOWN");

        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(userRepository.findById(2L)).thenReturn(Optional.of(cashier));
        when(userRepository.findByUsername("fan")).thenReturn(Optional.of(unknownRole));

        UserDetails adminDetails = service.loadUserByUsername("admin");
        assertThat(adminDetails.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");

        UserDetails cashierDetails = service.loadUserById(2L);
        assertThat(cashierDetails.getAuthorities()).extracting("authority").containsExactly("ROLE_CASHIER");

        // Unknown role strings safely downgrade to ROLE_USER
        UserDetails fanDetails = service.loadUserByUsername("fan");
        assertThat(fanDetails.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
    }

    @Test
    void throwsUsernameNotFoundForUnknownUsers() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.loadUserByUsername("ghost"))
                .isInstanceOf(UsernameNotFoundException.class);

        when(userRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.loadUserById(999L))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
