package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.service.UserService;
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
class UserDashboardControllerTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private UserDashboardController controller;

    @Test
    void getUserBookingsMapsCurrentUsersBookingsToDtos() {
        User current = new User();
        current.setId(4L);
        current.setUsername("fan4");

        Event event = new Event();
        event.setTitle("Der Klassiker");

        Booking booking = new Booking();
        booking.setId(12L);
        booking.setBookingReference("BK-12");
        booking.setEvent(event);
        booking.setNumberOfTickets(3);
        booking.setTotalAmount(new BigDecimal("600000"));
        booking.setStatus(Booking.BookingStatus.CONFIRMED);

        when(userService.getCurrentUser()).thenReturn(current);
        when(bookingRepository.findByUser(current)).thenReturn(List.of(booking));

        List<BookingDTO> results = controller.getUserBookings();
        assertEquals(1, results.size());
        assertEquals("BK-12", results.get(0).getBookingReference());
        assertEquals("Der Klassiker", results.get(0).getEventTitle());
        assertEquals("CONFIRMED", results.get(0).getStatus());
    }
}
