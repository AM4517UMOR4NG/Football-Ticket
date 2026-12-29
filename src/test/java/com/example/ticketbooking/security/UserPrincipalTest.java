package com.example.ticketbooking.security;

import com.example.ticketbooking.entity.User;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserPrincipalTest {

    @Test
    void createMapsAdminCashierAndDefaultUserRoles() {
        User admin = new User();
        admin.setId(1L);
        admin.setUsername("admin1");
        admin.setEmail("admin@example.com");
        admin.setFullName("Admin One");
        admin.setPassword("secret");
        admin.setRole("ADMIN");

        UserPrincipal adminPrincipal = UserPrincipal.create(admin);
        assertEquals(1L, adminPrincipal.getId());
        assertEquals("admin1", adminPrincipal.getUsername());
        assertEquals("admin@example.com", adminPrincipal.getEmail());
        assertEquals("Admin One", adminPrincipal.getFullName());
        assertTrue(adminPrincipal.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())));

        User cashier = new User();
        cashier.setId(2L);
        cashier.setUsername("cashier1");
        cashier.setRole(" cashier ");
        assertTrue(UserPrincipal.create(cashier).getAuthorities().stream()
                .anyMatch(a -> "ROLE_CASHIER".equals(a.getAuthority())));

        User fallback = new User();
        fallback.setId(3L);
        fallback.setUsername("fan1");
        fallback.setRole("UNKNOWN");
        UserPrincipal fanPrincipal = UserPrincipal.create(fallback);
        assertTrue(fanPrincipal.getAuthorities().stream()
                .anyMatch(a -> "ROLE_USER".equals(a.getAuthority())));
        assertTrue(fanPrincipal.isAccountNonExpired());
        assertTrue(fanPrincipal.isAccountNonLocked());
        assertTrue(fanPrincipal.isCredentialsNonExpired());
        assertTrue(fanPrincipal.isEnabled());
    }

    @Test
    void equalsAndHashCodeUseUserId() {
        User first = new User();
        first.setId(10L);
        first.setUsername("u1");

        User second = new User();
        second.setId(10L);
        second.setUsername("u2");

        User third = new User();
        third.setId(11L);
        third.setUsername("u1");

        UserPrincipal p1 = UserPrincipal.create(first);
        UserPrincipal p2 = UserPrincipal.create(second);
        UserPrincipal p3 = UserPrincipal.create(third);

        assertEquals(p1, p2);
        assertEquals(p1.hashCode(), p2.hashCode());
        assertNotEquals(p1, p3);
        assertNotEquals(p1, null);
    }
}
