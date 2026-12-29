package com.example.ticketbooking.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class BookingEntityTest {

    @Test
    void defaultsStatusesAndFieldAccessorsWork() {
        Booking booking = new Booking();
        assertEquals(Booking.BookingStatus.CONFIRMED, booking.getStatus());
        assertNotNull(booking.getBookingDate());

        LocalDateTime now = LocalDateTime.now();
        booking.setId(1L);
        booking.setBookingReference("BK-100");
        booking.setNumberOfTickets(2);
        booking.setTotalAmount(new BigDecimal("500000"));
        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setPaymentType("qris");
        booking.setPaymentDate(now);
        booking.setSnapToken("tok-1");
        booking.setCheckedInAt(now);
        booking.setCheckedInBy("cashier1");
        booking.setIdempotencyKey("idem-key-123456");

        assertEquals("BK-100", booking.getBookingReference());
        assertEquals(Booking.BookingStatus.COMPLETED, booking.getStatus());
        assertEquals("cashier1", booking.getCheckedInBy());
        assertEquals("idem-key-123456", booking.getIdempotencyKey());
        assertEquals(4, Booking.BookingStatus.values().length);
    }
}
