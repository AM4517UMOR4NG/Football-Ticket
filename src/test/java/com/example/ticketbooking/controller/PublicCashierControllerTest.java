package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.repository.BookingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicCashierControllerTest {

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private PublicCashierController controller;

    @Test
    void returnsMappedBookingsAndHealthCheckMap() {
        Event event = new Event();
        event.setTitle("Derby della Madonnina");
        Booking booking = new Booking();
        booking.setId(1L);
        booking.setBookingReference("BK-PUB-1");
        booking.setEvent(event);
        booking.setNumberOfTickets(2);
        booking.setTotalAmount(new BigDecimal("400000"));
        booking.setStatus(Booking.BookingStatus.CONFIRMED);

        when(bookingRepository.findAll()).thenReturn(List.of(booking));

        List<BookingDTO> list = controller.getAllBookings();
        assertEquals(1, list.size());
        assertEquals("BK-PUB-1", list.get(0).getBookingReference());
        assertEquals("Derby della Madonnina", list.get(0).getEventTitle());
        assertEquals("ok", controller.testEndpoint().get("status"));
    }
}
