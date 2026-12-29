package com.example.ticketbooking.repository;

import com.example.ticketbooking.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    private User newUser(String username, String email, String fullName, String role, String googleId) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setFullName(fullName);
        u.setRole(role);
        u.setGoogleId(googleId);
        u.setPassword("$2a$10$dummyhash");
        u.setTokenVersion(0);
        return userRepository.saveAndFlush(u);
    }

    @Test
    void lookupByUsernameEmailGoogleIdRoleAndSearchWork() {
        long initialUsers = userRepository.countByRole("USER");

        User alpha = newUser("jpa_alpha_01", "jpa_alpha_01@example.com", "Alpha Supporter", "USER", "g-jpa-alpha-01");
        User beta = newUser("jpa_beta_02", "jpa_beta_02@example.com", "Beta Cashier", "CASHIER", null);

        assertThat(userRepository.findByUsername("jpa_alpha_01")).isPresent()
                .get().extracting(User::getId).isEqualTo(alpha.getId());
        assertThat(userRepository.findByEmail("jpa_beta_02@example.com")).isPresent()
                .get().extracting(User::getId).isEqualTo(beta.getId());
        assertThat(userRepository.findByGoogleId("g-jpa-alpha-01")).isPresent()
                .get().extracting(User::getUsername).isEqualTo("jpa_alpha_01");

        assertThat(userRepository.countByRole("USER")).isEqualTo(initialUsers + 1);
        assertThat(userRepository.findByRole("CASHIER"))
                .extracting(User::getUsername)
                .contains("jpa_beta_02");

        List<User> searchResults = userRepository
                .findByUsernameContainingIgnoreCaseOrEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase("SUPPORTER");
        assertThat(searchResults).extracting(User::getUsername).contains("jpa_alpha_01");
    }
}
