package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingRequestDTO;
import com.example.ticketbooking.dto.BookingResponseDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.exception.IdempotencyConflictException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.service.BookingService;
import com.example.ticketbooking.service.QrCodeService;
import com.example.ticketbooking.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

    @Mock
    private BookingService bookingService;

    @Mock
    private UserService userService;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private QrCodeService qrCodeService;

    @InjectMocks
    private BookingController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private User authUser(Long id, String username, String role) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setRole(role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, null, List.of()));
        when(userService.findByUsername(username)).thenReturn(Optional.of(u));
        return u;
    }

    @Test
    void createBookingHandlesValidationUnauthIdempotencyReplayAndConflicts() {
        BookingRequestDTO req = new BookingRequestDTO();
        req.setEventId(10L);
        req.setNumberOfTickets(2);

        BeanPropertyBindingResult errorResult = new BeanPropertyBindingResult(req, "bookingRequestDTO");
        errorResult.addError(new FieldError("bookingRequestDTO", "numberOfTickets", "must be at least 1"));
        ResponseEntity<?> validationRes = controller.createBooking(req, errorResult, null, null);
        assertEquals(400, validationRes.getStatusCode().value());
        assertInstanceOf(Map.class, validationRes.getBody());

        BeanPropertyBindingResult cleanResult = new BeanPropertyBindingResult(req, "bookingRequestDTO");
        assertEquals(401, controller.createBooking(req, cleanResult, null, null).getStatusCode().value());

        authUser(1L, "fan1", "USER");
        assertEquals(403, controller.createBooking(req, cleanResult, 2L, null).getStatusCode().value());

        BookingResponseDTO dto = new BookingResponseDTO();
        dto.setBookingReference("BK-100");
        when(bookingService.createBookingWithIdempotency(req, 1L, "idem-12345678"))
                .thenReturn(new BookingService.BookingCreationResult(dto, true));

        ResponseEntity<?> replayed = controller.createBooking(req, cleanResult, 1L, "idem-12345678");
        assertEquals(200, replayed.getStatusCode().value());
        assertEquals("true", replayed.getHeaders().getFirst("X-Idempotent-Replayed"));

        when(bookingService.createBookingWithIdempotency(req, 1L, "idem-conflict"))
                .thenThrow(new IdempotencyConflictException("payload mismatch"));
        assertEquals(409, controller.createBooking(req, cleanResult, null, "idem-conflict").getStatusCode().value());

        when(bookingService.createBookingWithIdempotency(req, 1L, "idem-race-1234"))
                .thenThrow(new DataIntegrityViolationException("unique"));
        when(bookingService.replayIdempotentBooking(req, 1L, "idem-race-1234"))
                .thenReturn(new BookingService.BookingCreationResult(dto, true));
        ResponseEntity<?> raceReplay = controller.createBooking(req, cleanResult, null, "idem-race-1234");
        assertEquals(200, raceReplay.getStatusCode().value());
        assertEquals("true", raceReplay.getHeaders().getFirst("X-Idempotent-Replayed"));

        when(bookingService.createBookingWithIdempotency(req, 1L, null))
                .thenThrow(new IllegalStateException("pending cap"));
        assertEquals(429, controller.createBooking(req, cleanResult, null, null).getStatusCode().value());

        when(bookingService.createBookingWithIdempotency(req, 1L, "idem-soldout"))
                .thenThrow(new IllegalArgumentException("Not enough seats available"));
        ResponseEntity<?> badReq = controller.createBooking(req, cleanResult, null, "idem-soldout");
        assertEquals(400, badReq.getStatusCode().value());
        Map<?, ?> errBody = assertInstanceOf(Map.class, badReq.getBody());
        assertEquals("Not enough seats available", errBody.get("error"));
    }

    @Test
    void cancelConfirmAndUserListingEnforceOwnershipRules() {
        authUser(1L, "fan1", "USER");
        assertEquals(403, controller.cancelBooking(10L, 2L).getStatusCode().value());
        assertEquals(403, controller.getUserBookings(2L).getStatusCode().value());

        BookingResponseDTO cancelled = new BookingResponseDTO();
        cancelled.setStatus("CANCELLED");
        when(bookingService.cancelBooking(10L, 1L, false)).thenReturn(cancelled);
        assertEquals(200, controller.cancelBooking(10L, 1L).getStatusCode().value());

        when(bookingService.getUserBookings(1L)).thenReturn(List.of(cancelled));
        assertEquals(200, controller.getCurrentUserBookings().getStatusCode().value());

        BookingResponseDTO confirmed = new BookingResponseDTO();
        confirmed.setStatus("CONFIRMED");
        when(bookingService.confirmBookingAsStaff(10L)).thenReturn(confirmed);
        assertEquals(200, controller.confirmBooking(10L).getStatusCode().value());

        authUser(7L, "cashier1", "CASHIER");
        when(bookingService.cancelBooking(25L, 7L, false, true)).thenReturn(cancelled);
        assertEquals(200, controller.cancelBooking(25L, 1L).getStatusCode().value());
        verify(bookingService).cancelBooking(25L, 7L, false, true);
    }

    @Test
    void getBookingQrCodeChecksOwnershipAndConfirmedStatus() {
        User fan = authUser(1L, "fan1", "USER");
        User other = new User();
        other.setId(2L);

        when(bookingRepository.findByBookingReference("MISSING")).thenReturn(Optional.empty());
        assertEquals(404, controller.getBookingQrCode("MISSING", 240).getStatusCode().value());

        Booking othersBooking = new Booking();
        othersBooking.setUser(other);
        othersBooking.setStatus(Booking.BookingStatus.CONFIRMED);
        when(bookingRepository.findByBookingReference("BK-OTHER")).thenReturn(Optional.of(othersBooking));
        assertEquals(403, controller.getBookingQrCode("BK-OTHER", 240).getStatusCode().value());

        Booking pending = new Booking();
        pending.setUser(fan);
        pending.setStatus(Booking.BookingStatus.PENDING);
        when(bookingRepository.findByBookingReference("BK-PEND")).thenReturn(Optional.of(pending));
        assertEquals(409, controller.getBookingQrCode("BK-PEND", 240).getStatusCode().value());

        Booking confirmed = new Booking();
        confirmed.setBookingReference("BK-OK");
        confirmed.setUser(fan);
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);
        when(bookingRepository.findByBookingReference("BK-OK")).thenReturn(Optional.of(confirmed));
        when(qrCodeService.buildTicketPayload(confirmed)).thenReturn("payload");
        when(qrCodeService.generateQrCodePng("payload", 240)).thenReturn(new byte[]{1, 2, 3});

        ResponseEntity<?> qrRes = controller.getBookingQrCode("BK-OK", 240);
        assertEquals(200, qrRes.getStatusCode().value());
        assertEquals(MediaType.IMAGE_PNG, qrRes.getHeaders().getContentType());
        assertTrue(qrRes.getHeaders().getCacheControl().contains("no-store"));
    }
}
