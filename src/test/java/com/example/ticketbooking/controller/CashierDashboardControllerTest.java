package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.service.BookingExportService;
import com.example.ticketbooking.service.BookingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CashierDashboardControllerTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingService bookingService;

    @Mock
    private BookingExportService bookingExportService;

    @InjectMocks
    private CashierDashboardController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bookingsLookupStatusFilteringAndExportWork() {
        Event event = new Event();
        event.setTitle("El Clasico");
        Booking booking = new Booking();
        booking.setId(7L);
        booking.setBookingReference("BK-7");
        booking.setEvent(event);
        booking.setNumberOfTickets(2);
        booking.setTotalAmount(new BigDecimal("500000"));
        booking.setStatus(Booking.BookingStatus.CONFIRMED);

        when(bookingRepository.findAll()).thenReturn(List.of(booking));
        when(bookingRepository.findByBookingReference("BK-7")).thenReturn(Optional.of(booking));
        when(bookingRepository.findByStatus(Booking.BookingStatus.CONFIRMED)).thenReturn(List.of(booking));
        when(bookingExportService.exportBookingsCsv(null)).thenReturn("csv-body");

        assertEquals("ok", controller.testEndpoint().get("status"));
        assertEquals(1, controller.getAllBookings().size());

        BookingDTO byRef = controller.getBookingByReference("BK-7");
        assertEquals("El Clasico", byRef.getEventTitle());
        assertEquals(1, controller.getBookingsByStatus("confirmed").size());
        assertTrue(controller.getBookingsByStatus("INVALID_STATUS").isEmpty());

        ResponseEntity<byte[]> exported = controller.exportBookingsCsv(null);
        assertEquals(200, exported.getStatusCode().value());
        assertTrue(exported.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION).contains("cashier-bookings.csv"));
        assertEquals("csv-body", new String(exported.getBody(), StandardCharsets.UTF_8));
    }

    @Test
    void checkInTicketMapsSuccessAndErrorStatusCodes() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("cashier1", null, List.of()));

        assertEquals(400, controller.checkInTicket(null).getStatusCode().value());

        when(bookingService.checkInTicket("qr-ok", null, "cashier1"))
                .thenReturn(Map.of("bookingReference", "BK-7", "status", "COMPLETED"));
        assertEquals(200, controller.checkInTicket(Map.of("qrPayload", "qr-ok")).getStatusCode().value());

        when(bookingService.checkInTicket(null, "BK-404", "cashier1"))
                .thenThrow(new ResourceNotFoundException("Not found"));
        assertEquals(404, controller.checkInTicket(Map.of("bookingReference", "BK-404")).getStatusCode().value());

        when(bookingService.checkInTicket(null, "BK-DUP", "cashier1"))
                .thenThrow(new IllegalStateException("Already checked in"));
        assertEquals(409, controller.checkInTicket(Map.of("bookingReference", "BK-DUP")).getStatusCode().value());

        when(bookingService.checkInTicket("bad-qr", null, "cashier1"))
                .thenThrow(new IllegalArgumentException("Tampered signature"));
        assertEquals(400, controller.checkInTicket(Map.of("qrPayload", "bad-qr")).getStatusCode().value());
    }
}
