package com.example.ticketbooking.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class UserEntityTest {

    @Test
    void defaultsAndSafeTokenVersionAndPreUpdateWork() {
        User user = new User();
        assertEquals(0, user.getSafeTokenVersion());
        assertNotNull(user.getCreatedAt());
        assertNotNull(user.getUpdatedAt());

        user.setTokenVersion(null);
        assertEquals(0, user.getSafeTokenVersion());

        user.setTokenVersion(4);
        assertEquals(4, user.getSafeTokenVersion());

        LocalDateTime earlier = LocalDateTime.now().minusDays(1);
        user.setUpdatedAt(earlier);
        user.onUpdate();
        assertTrue(user.getUpdatedAt().isAfter(earlier));
    }

    @Test
    void toStringExcludesBookingsRelationship() {
        User user = new User();
        user.setUsername("fan1");
        user.setBookings(java.util.List.of(new Booking()));
        assertFalse(user.toString().contains("bookings="));
    }
}
