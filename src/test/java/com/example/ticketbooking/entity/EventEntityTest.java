package com.example.ticketbooking.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class EventEntityTest {

    @Test
    void defaultsStatusesAndToStringExclusionWork() {
        Event event = new Event();
        assertEquals(Event.EventStatus.ACTIVE, event.getStatus());
        assertNotNull(event.getCreatedAt());

        event.setId(5L);
        event.setTitle("El Clasico");
        event.setVenue("Santiago Bernabeu");
        event.setEventDate(LocalDateTime.now().plusDays(14));
        event.setTotalSeats(80000);
        event.setAvailableSeats(75000);
        event.setPrice(new BigDecimal("2500000"));
        event.setLeague(new League());

        assertEquals("El Clasico", event.getTitle());
        assertEquals(75000, event.getAvailableSeats());
        assertFalse(event.toString().contains("league="));
        assertEquals(3, Event.EventStatus.values().length);
    }
}
