package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.BookingRequestDTO;
import com.example.ticketbooking.dto.BookingResponseDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.exception.IdempotencyConflictException;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.security.SecurityAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private MidtransService midtransService;

    @Mock
    private QrCodeService qrCodeService;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(bookingService, "maxPendingPerUser", 5);
        ReflectionTestUtils.setField(bookingService, "pendingTtlMinutes", 30L);
    }

    private User sampleUser(Long id) {
        User user = new User();
        user.setId(id);
        user.setUsername("fan" + id);
        user.setFullName("Supporter " + id);
        user.setEmail("fan" + id + "@example.com");
        user.setRole("USER");
        return user;
    }

    private Event sampleEvent(Long id, int availableSeats) {
        Event event = new Event();
        event.setId(id);
        event.setTitle("Arsenal vs Chelsea");
        event.setVenue("Emirates Stadium");
        event.setEventDate(LocalDateTime.now().plusDays(10));
        event.setTotalSeats(100);
        event.setAvailableSeats(availableSeats);
        event.setPrice(new BigDecimal("250000"));
        event.setStatus(Event.EventStatus.ACTIVE);
        return event;
    }

    @Test
    void createBookingReservesSeatsAndGeneratesSnapToken() throws Exception {
        User user = sampleUser(1L);
        Event event = sampleEvent(10L, 20);
        BookingRequestDTO req = new BookingRequestDTO();
        req.setEventId(10L);
        req.setNumberOfTickets(2);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(bookingRepository.countByUser_IdAndStatus(1L, Booking.BookingStatus.PENDING)).thenReturn(0L);
        when(midtransService.isConfigured()).thenReturn(true);
        when(midtransService.createSnapTransaction(any(Booking.class)))
                .thenReturn(Map.of("token", "snap-tok-1", "redirect_url", "https://pay.test/snap-tok-1"));

        BookingResponseDTO response = bookingService.createBooking(req, 1L);

        assertEquals(18, event.getAvailableSeats());
        assertEquals(2, response.getNumberOfTickets());
        assertEquals(500000.0, response.getTotalAmount());
        assertEquals("PENDING", response.getStatus());
        assertEquals("snap-tok-1", response.getSnapToken());
        assertEquals("https://pay.test/snap-tok-1", response.getRedirectUrl());
        verify(bookingRepository).saveAndFlush(any(Booking.class));
    }

    @Test
    void createBookingRejectsInvalidInputAndPastEvents() {
        assertThrows(IllegalArgumentException.class, () -> bookingService.createBooking(null, 1L));

        BookingRequestDTO zeroTickets = new BookingRequestDTO();
        zeroTickets.setEventId(10L);
        zeroTickets.setNumberOfTickets(0);
        assertThrows(IllegalArgumentException.class, () -> bookingService.createBooking(zeroTickets, 1L));

        BookingRequestDTO pastReq = new BookingRequestDTO();
        pastReq.setEventId(10L);
        pastReq.setNumberOfTickets(1);
        Event pastEvent = sampleEvent(10L, 10);
        pastEvent.setEventDate(LocalDateTime.now().minusHours(2));

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser(1L)));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(pastEvent));
        when(bookingRepository.countByUser_IdAndStatus(1L, Booking.BookingStatus.PENDING)).thenReturn(0L);

        assertThrows(IllegalArgumentException.class, () -> bookingService.createBooking(pastReq, 1L));
    }

    @Test
    void createBookingEnforcesPendingCapAndSeatAvailability() {
        BookingRequestDTO req = new BookingRequestDTO();
        req.setEventId(10L);
        req.setNumberOfTickets(4);

        when(userRepository.findById(1L)).thenReturn(Optional.of(sampleUser(1L)));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(sampleEvent(10L, 2)));
        when(bookingRepository.countByUser_IdAndStatus(1L, Booking.BookingStatus.PENDING)).thenReturn(5L);

        assertThrows(IllegalStateException.class, () -> bookingService.createBooking(req, 1L));

        when(bookingRepository.countByUser_IdAndStatus(1L, Booking.BookingStatus.PENDING)).thenReturn(0L);
        assertThrows(IllegalArgumentException.class, () -> bookingService.createBooking(req, 1L));
    }

    @Test
    void createBookingWithIdempotencyReplaysExactMatchAndRejectsPayloadMismatch() {
        User user = sampleUser(1L);
        Event event = sampleEvent(10L, 50);
        Booking existing = new Booking();
        existing.setId(77L);
        existing.setBookingReference("BK-EXIST-1");
        existing.setUser(user);
        existing.setEvent(event);
        existing.setNumberOfTickets(2);
        existing.setTotalAmount(new BigDecimal("500000"));
        existing.setStatus(Booking.BookingStatus.PENDING);

        BookingRequestDTO sameReq = new BookingRequestDTO();
        sameReq.setEventId(10L);
        sameReq.setNumberOfTickets(2);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(bookingRepository.findByUser_IdAndIdempotencyKey(1L, "idem-key-123456"))
                .thenReturn(Optional.of(existing));

        BookingService.BookingCreationResult replayed =
                bookingService.createBookingWithIdempotency(sameReq, 1L, "idem-key-123456");

        assertTrue(replayed.replayed());
        assertEquals("BK-EXIST-1", replayed.booking().getBookingReference());
        verify(eventRepository, never()).findByIdForUpdate(anyLong());

        BookingRequestDTO differentReq = new BookingRequestDTO();
        differentReq.setEventId(10L);
        differentReq.setNumberOfTickets(3);

        assertThrows(IdempotencyConflictException.class,
                () -> bookingService.createBookingWithIdempotency(differentReq, 1L, "idem-key-123456"));

        assertThrows(IllegalArgumentException.class,
                () -> bookingService.createBookingWithIdempotency(sameReq, 1L, "bad"));
    }

    @Test
    void cancelBookingRestoresSeatsAndRejectsOtherUsers() {
        User owner = sampleUser(1L);
        Event event = sampleEvent(10L, 95);
        Booking booking = new Booking();
        booking.setId(50L);
        booking.setBookingReference("BK-50");
        booking.setUser(owner);
        booking.setEvent(event);
        booking.setNumberOfTickets(3);
        booking.setTotalAmount(new BigDecimal("750000"));
        booking.setStatus(Booking.BookingStatus.PENDING);

        when(bookingRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(booking));

        assertThrows(AccessDeniedException.class, () -> bookingService.cancelBooking(50L, 2L, false));

        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        BookingResponseDTO cancelled = bookingService.cancelBooking(50L, 1L, false);

        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals(98, event.getAvailableSeats());
        verify(eventRepository).save(event);
        verify(bookingRepository).save(booking);
    }

    @Test
    void confirmBookingAsStaffTransitionsPendingAndRejectsCancelled() {
        Booking pending = new Booking();
        pending.setId(11L);
        pending.setBookingReference("BK-11");
        pending.setStatus(Booking.BookingStatus.PENDING);
        pending.setNumberOfTickets(1);
        pending.setTotalAmount(new BigDecimal("100000"));

        when(bookingRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(pending));

        BookingResponseDTO confirmed = bookingService.confirmBookingAsStaff(11L);

        assertEquals("CONFIRMED", confirmed.getStatus());
        assertEquals("manual_staff_confirm", pending.getPaymentType());
        assertNotNull(pending.getPaymentDate());

        Booking cancelled = new Booking();
        cancelled.setId(12L);
        cancelled.setStatus(Booking.BookingStatus.CANCELLED);
        when(bookingRepository.findByIdForUpdate(12L)).thenReturn(Optional.of(cancelled));

        assertThrows(IllegalArgumentException.class, () -> bookingService.confirmBookingAsStaff(12L));
    }

    @Test
    void checkInTicketVerifiesQrSignatureAndRejectsReusedOrTamperedTicket() {
        User user = sampleUser(1L);
        Event event = sampleEvent(10L, 50);
        Booking confirmed = new Booking();
        confirmed.setId(20L);
        confirmed.setBookingReference("BK-GATE-1");
        confirmed.setUser(user);
        confirmed.setEvent(event);
        confirmed.setNumberOfTickets(2);
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);

        when(qrCodeService.verifyTicketPayload("bad-payload")).thenReturn(false);
        assertThrows(IllegalArgumentException.class,
                () -> bookingService.checkInTicket("bad-payload", null, "gate1"));
        verify(securityAuditService).logSuspiciousActivity(eq("QR_INVALID_SIGNATURE"), eq("gate1"), anyString());

        when(qrCodeService.verifyTicketPayload("valid-payload")).thenReturn(true);
        when(qrCodeService.extractBookingReference("valid-payload")).thenReturn("BK-GATE-1");
        when(bookingRepository.findByBookingReferenceForUpdate("BK-GATE-1")).thenReturn(Optional.of(confirmed));

        Map<String, Object> receipt = bookingService.checkInTicket("valid-payload", null, "cashier1");
        assertEquals("BK-GATE-1", receipt.get("bookingReference"));
        assertEquals("COMPLETED", receipt.get("status"));
        assertEquals(Boolean.TRUE, receipt.get("signatureVerified"));
        assertEquals("cashier1", receipt.get("checkedInBy"));
        assertNotNull(receipt.get("checkedInAt"));

        // Second scan on the now-COMPLETED ticket must be rejected
        assertThrows(IllegalStateException.class,
                () -> bookingService.checkInTicket("valid-payload", null, "cashier1"));

        when(bookingRepository.findByBookingReferenceForUpdate("BK-MISSING")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.checkInTicket(null, "BK-MISSING", "cashier1"));
    }

    @Test
    void expireStalePendingBookingsCancelsAndRestoresInventory() {
        Event event = sampleEvent(10L, 90);
        Booking stale = new Booking();
        stale.setId(99L);
        stale.setEvent(event);
        stale.setNumberOfTickets(4);
        stale.setStatus(Booking.BookingStatus.PENDING);

        when(bookingRepository.findByStatusAndBookingDateBefore(eq(Booking.BookingStatus.PENDING), any(LocalDateTime.class)))
                .thenReturn(List.of(stale));
        when(bookingRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(stale));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        int expired = bookingService.expireStalePendingBookings();

        assertEquals(1, expired);
        assertEquals(Booking.BookingStatus.CANCELLED, stale.getStatus());
        assertEquals(94, event.getAvailableSeats());
        verify(eventRepository).save(event);
        verify(bookingRepository).save(stale);
    }

    @Test
    void staffAccountsBypassPendingBookingCapForWalkInSales() {
        User cashier = sampleUser(7L);
        cashier.setRole("CASHIER");
        Event event = sampleEvent(10L, 50);

        BookingRequestDTO req = new BookingRequestDTO();
        req.setEventId(10L);
        req.setNumberOfTickets(2);

        when(userRepository.findById(7L)).thenReturn(Optional.of(cashier));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(midtransService.isConfigured()).thenReturn(false);

        BookingResponseDTO created = bookingService.createBooking(req, 7L);
        assertEquals("PENDING", created.getStatus());
        assertEquals(48, event.getAvailableSeats());
        verify(bookingRepository, never()).countByUser_IdAndStatus(7L, Booking.BookingStatus.PENDING);
    }

    @Test
    void cashierCanCancelPendingBookingOfCustomerButNotConfirmedBooking() {
        User owner = sampleUser(1L);
        Event event = sampleEvent(10L, 90);

        Booking pending = new Booking();
        pending.setId(60L);
        pending.setBookingReference("BK-PEND-60");
        pending.setUser(owner);
        pending.setEvent(event);
        pending.setNumberOfTickets(2);
        pending.setTotalAmount(new BigDecimal("500000"));
        pending.setStatus(Booking.BookingStatus.PENDING);

        when(bookingRepository.findByIdForUpdate(60L)).thenReturn(Optional.of(pending));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        BookingResponseDTO cancelled = bookingService.cancelBooking(60L, 7L, false, true);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertEquals(92, event.getAvailableSeats());
        verify(securityAuditService).logAdminSecurityAction(
                eq("CASHIER_CANCELLED_PENDING_BOOKING"), eq("cashier#7"), contains("BK-PEND-60"));

        Booking confirmed = new Booking();
        confirmed.setId(61L);
        confirmed.setBookingReference("BK-CONF-61");
        confirmed.setUser(owner);
        confirmed.setEvent(event);
        confirmed.setNumberOfTickets(1);
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);

        when(bookingRepository.findByIdForUpdate(61L)).thenReturn(Optional.of(confirmed));
        assertThrows(AccessDeniedException.class, () -> bookingService.cancelBooking(61L, 7L, false, true));
    }

    @Test
    void confirmAndCheckInRejectCancelledOrPastEvents() {
        Event cancelledEvent = sampleEvent(15L, 50);
        cancelledEvent.setStatus(Event.EventStatus.CANCELLED);

        Booking pendingCancelledEvent = new Booking();
        pendingCancelledEvent.setId(70L);
        pendingCancelledEvent.setStatus(Booking.BookingStatus.PENDING);
        pendingCancelledEvent.setEvent(cancelledEvent);

        when(bookingRepository.findByIdForUpdate(70L)).thenReturn(Optional.of(pendingCancelledEvent));
        assertThrows(IllegalArgumentException.class, () -> bookingService.confirmBookingAsStaff(70L));

        Event pastEvent = sampleEvent(16L, 50);
        pastEvent.setEventDate(LocalDateTime.now().minusHours(3));
        Booking pendingPastEvent = new Booking();
        pendingPastEvent.setId(71L);
        pendingPastEvent.setStatus(Booking.BookingStatus.PENDING);
        pendingPastEvent.setEvent(pastEvent);

        when(bookingRepository.findByIdForUpdate(71L)).thenReturn(Optional.of(pendingPastEvent));
        assertThrows(IllegalArgumentException.class, () -> bookingService.confirmBookingAsStaff(71L));

        Booking confirmedCancelledEvent = new Booking();
        confirmedCancelledEvent.setId(72L);
        confirmedCancelledEvent.setBookingReference("BK-CANCELLED-EVT");
        confirmedCancelledEvent.setStatus(Booking.BookingStatus.CONFIRMED);
        confirmedCancelledEvent.setEvent(cancelledEvent);

        when(bookingRepository.findByBookingReferenceForUpdate("BK-CANCELLED-EVT"))
                .thenReturn(Optional.of(confirmedCancelledEvent));
        assertThrows(IllegalStateException.class,
                () -> bookingService.checkInTicket(null, "BK-CANCELLED-EVT", "cashier1"));
    }
}
