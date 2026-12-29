package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.BookingRequestDTO;
import com.example.ticketbooking.dto.BookingResponseDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class BookingService {
    private static final Logger logger = LoggerFactory.getLogger(BookingService.class);

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private MidtransService midtransService;

    @Autowired
    private QrCodeService qrCodeService;

    @Autowired
    private com.example.ticketbooking.security.SecurityAuditService securityAuditService;

    @Autowired(required = false)
    private com.example.ticketbooking.metrics.TicketingMetrics ticketingMetrics;

    @Value("${app.bookings.max-pending-per-user:5}")
    private int maxPendingPerUser;

    @Value("${app.bookings.pending-ttl-minutes:30}")
    private long pendingTtlMinutes;

    private static final java.util.regex.Pattern IDEMPOTENCY_KEY_PATTERN =
            java.util.regex.Pattern.compile("^[A-Za-z0-9._:-]{8,128}$");

    public record BookingCreationResult(BookingResponseDTO booking, boolean replayed) {}

    @Transactional
    public BookingResponseDTO createBooking(BookingRequestDTO requestDTO, Long userId) {
        return createBookingWithIdempotency(requestDTO, userId, null).booking();
    }

    @Transactional
    public BookingCreationResult createBookingWithIdempotency(
            BookingRequestDTO requestDTO, Long userId, String rawIdempotencyKey) {
        if (requestDTO == null) {
            throw new IllegalArgumentException("Booking request is required");
        }
        if (requestDTO.getEventId() == null) {
            throw new IllegalArgumentException("Event ID is required");
        }
        if (requestDTO.getNumberOfTickets() == null || requestDTO.getNumberOfTickets() <= 0
                || requestDTO.getNumberOfTickets() > 10) {
            throw new IllegalArgumentException("Number of tickets must be between 1 and 10");
        }

        String idempotencyKey = normalizeIdempotencyKey(rawIdempotencyKey);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        // Fast-path idempotent replay (checked before pending cap and before acquiring row locks)
        if (idempotencyKey != null) {
            java.util.Optional<Booking> existing = bookingRepository.findByUser_IdAndIdempotencyKey(userId, idempotencyKey);
            if (existing.isPresent()) {
                return verifyAndReplayIdempotentBooking(existing.get(), requestDTO);
            }
        }

        Event event = eventRepository.findByIdForUpdate(requestDTO.getEventId())
                .orElseThrow(() -> new IllegalArgumentException("Event not found"));

        // Re-check after acquiring the event row lock to handle concurrent identical retries without duplicate inserts
        if (idempotencyKey != null) {
            java.util.Optional<Booking> existingAfterLock =
                    bookingRepository.findByUser_IdAndIdempotencyKey(userId, idempotencyKey);
            if (existingAfterLock.isPresent()) {
                return verifyAndReplayIdempotentBooking(existingAfterLock.get(), requestDTO);
            }
        }

        boolean isStaff = "CASHIER".equalsIgnoreCase(user.getRole()) || "ADMIN".equalsIgnoreCase(user.getRole());
        if (maxPendingPerUser > 0 && !isStaff) {
            long currentPending = bookingRepository.countByUser_IdAndStatus(userId, Booking.BookingStatus.PENDING);
            if (currentPending >= maxPendingPerUser) {
                throw new IllegalStateException(
                        "You have reached the maximum number of pending unpaid bookings (" + maxPendingPerUser
                                + "). Please complete or cancel an existing reservation first.");
            }
        }

        if (event.getStatus() != Event.EventStatus.ACTIVE) {
            throw new IllegalArgumentException("Event is not active for booking");
        }
        if (event.getEventDate() != null && event.getEventDate().isBefore(java.time.LocalDateTime.now())) {
            throw new IllegalArgumentException("Cannot book tickets for a past event");
        }
        if (event.getAvailableSeats() < requestDTO.getNumberOfTickets()) {
            throw new IllegalArgumentException("Not enough available seats");
        }

        Booking booking = new Booking();
        booking.setUser(user);
        booking.setEvent(event);
        booking.setNumberOfTickets(requestDTO.getNumberOfTickets());
        booking.setTotalAmount(
                event.getPrice().multiply(java.math.BigDecimal.valueOf(requestDTO.getNumberOfTickets())));
        booking.setStatus(Booking.BookingStatus.PENDING);
        booking.setBookingReference(generateBookingReference());
        booking.setIdempotencyKey(idempotencyKey);

        event.setAvailableSeats(event.getAvailableSeats() - requestDTO.getNumberOfTickets());
        eventRepository.save(event);
        bookingRepository.saveAndFlush(booking);

        // Create Midtrans Snap token only if gateway is configured
        BookingResponseDTO dto = mapToDto(booking);
        if (midtransService.isConfigured()) {
            try {
                Map<String, String> snapResult = midtransService.createSnapTransaction(booking);
                dto.setSnapToken(snapResult.get("token"));
                dto.setRedirectUrl(snapResult.get("redirect_url"));
                booking.setSnapToken(snapResult.get("token"));
                bookingRepository.save(booking);
            } catch (Exception e) {
                logger.error("Failed to create Midtrans token for booking {}: {}",
                        booking.getBookingReference(), e.getMessage());
            }
        }

        if (ticketingMetrics != null) {
            ticketingMetrics.recordBookingCreated(false);
        }
        return new BookingCreationResult(dto, false);
    }

    @Transactional(readOnly = true)
    public BookingCreationResult replayIdempotentBooking(
            BookingRequestDTO requestDTO, Long userId, String rawIdempotencyKey) {
        String key = normalizeIdempotencyKey(rawIdempotencyKey);
        if (key == null) {
            throw new com.example.ticketbooking.exception.IdempotencyConflictException(
                    "Duplicate booking conflict detected");
        }
        Booking existing = bookingRepository.findByUser_IdAndIdempotencyKey(userId, key)
                .orElseThrow(() -> new com.example.ticketbooking.exception.IdempotencyConflictException(
                        "Idempotency-Key conflict detected"));
        return verifyAndReplayIdempotentBooking(existing, requestDTO);
    }

    private String normalizeIdempotencyKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String trimmed = rawKey.trim();
        if (!IDEMPOTENCY_KEY_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(
                    "Invalid Idempotency-Key header: must be 8-128 characters using letters, digits, '.', '_', ':', or '-'");
        }
        return trimmed;
    }

    private BookingCreationResult verifyAndReplayIdempotentBooking(Booking existing, BookingRequestDTO requestDTO) {
        Long existingEventId = existing.getEvent() != null ? existing.getEvent().getId() : null;
        if (!java.util.Objects.equals(existingEventId, requestDTO.getEventId())
                || !java.util.Objects.equals(existing.getNumberOfTickets(), requestDTO.getNumberOfTickets())) {
            throw new com.example.ticketbooking.exception.IdempotencyConflictException(
                    "Idempotency-Key was already used with a different booking payload");
        }
        if (ticketingMetrics != null) {
            ticketingMetrics.recordBookingCreated(true);
        }
        return new BookingCreationResult(mapToDto(existing), true);
    }

    /**
     * Automatically cancels stale unpaid PENDING bookings and atomically restores reserved seat inventory.
     */
    @Scheduled(fixedDelayString = "${app.bookings.expiration-sweep-ms:60000}")
    @Transactional
    public int expireStalePendingBookings() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(Math.max(1L, pendingTtlMinutes));
        List<Booking> staleBookings = bookingRepository.findByStatusAndBookingDateBefore(
                Booking.BookingStatus.PENDING, cutoff);
        int expiredCount = 0;
        for (Booking candidate : staleBookings) {
            Booking locked = bookingRepository.findByIdForUpdate(candidate.getId()).orElse(null);
            if (locked == null || locked.getStatus() != Booking.BookingStatus.PENDING) {
                continue;
            }
            locked.setStatus(Booking.BookingStatus.CANCELLED);
            if (locked.getEvent() != null && locked.getEvent().getId() != null && locked.getNumberOfTickets() != null) {
                Event event = eventRepository.findByIdForUpdate(locked.getEvent().getId()).orElse(null);
                if (event != null) {
                    int restoredSeats = Math.min(event.getTotalSeats(),
                            event.getAvailableSeats() + locked.getNumberOfTickets());
                    event.setAvailableSeats(restoredSeats);
                    eventRepository.save(event);
                }
            }
            bookingRepository.save(locked);
            expiredCount++;
        }
        if (expiredCount > 0) {
            logger.info("Expired {} stale PENDING booking(s) and restored seat inventory", expiredCount);
            if (ticketingMetrics != null) {
                ticketingMetrics.recordBookingsExpired(expiredCount);
            }
        }
        return expiredCount;
    }

    @Transactional(readOnly = true)
    public List<BookingResponseDTO> getUserBookings(Long userId) {
        logger.info("Fetching bookings for userId: {}", userId);
        List<Booking> bookings = bookingRepository.findByUser_Id(userId);
        if (bookings.isEmpty()) {
            logger.info("No bookings found for userId: {}", userId);
            return Collections.emptyList();
        }
        return bookings.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    @Transactional
    public BookingResponseDTO cancelBooking(Long bookingId, Long actingUserId, boolean isAdmin) {
        return cancelBooking(bookingId, actingUserId, isAdmin, false);
    }

    @Transactional
    public BookingResponseDTO cancelBooking(Long bookingId, Long actingUserId, boolean isAdmin, boolean isCashier) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        boolean isOwner = booking.getUser() != null && booking.getUser().getId().equals(actingUserId);
        if (!isAdmin && !isOwner) {
            if (!isCashier) {
                throw new AccessDeniedException("You are not allowed to cancel this booking");
            }
            if (booking.getStatus() != Booking.BookingStatus.PENDING) {
                throw new AccessDeniedException("Cashiers can only cancel unpaid PENDING bookings");
            }
        }
        if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
            throw new IllegalArgumentException("Booking already cancelled");
        }
        if (booking.getStatus() == Booking.BookingStatus.COMPLETED) {
            throw new IllegalArgumentException("Cannot cancel a completed booking");
        }
        if (!isAdmin && !isCashier && booking.getEvent() != null && booking.getEvent().getEventDate() != null
                && booking.getEvent().getEventDate().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("Cannot cancel a booking for an event that has already started");
        }
        booking.setStatus(Booking.BookingStatus.CANCELLED);
        if (booking.getEvent() != null && booking.getEvent().getId() != null) {
            Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId())
                    .orElse(booking.getEvent());
            int restoredSeats = Math.min(event.getTotalSeats(),
                    event.getAvailableSeats() + booking.getNumberOfTickets());
            event.setAvailableSeats(restoredSeats);
            eventRepository.save(event);
        }
        bookingRepository.save(booking);
        if (isCashier && !isOwner && securityAuditService != null) {
            securityAuditService.logAdminSecurityAction(
                    "CASHIER_CANCELLED_PENDING_BOOKING",
                    "cashier#" + actingUserId,
                    "Cancelled unpaid booking ref=" + booking.getBookingReference());
        }
        if (ticketingMetrics != null) {
            ticketingMetrics.recordBookingCancelled();
        }
        return mapToDto(booking);
    }

    @Transactional
    public BookingResponseDTO confirmBookingAsStaff(Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new IllegalArgumentException("Booking not found"));
        if (booking.getStatus() == Booking.BookingStatus.CONFIRMED) {
            throw new IllegalArgumentException("Booking already confirmed");
        }
        if (booking.getStatus() == Booking.BookingStatus.COMPLETED) {
            throw new IllegalArgumentException("Booking already completed");
        }
        if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
            throw new IllegalArgumentException("Cannot confirm a cancelled booking");
        }
        Event event = booking.getEvent();
        if (event != null) {
            if (event.getStatus() != null && event.getStatus() != Event.EventStatus.ACTIVE) {
                throw new IllegalArgumentException("Cannot confirm booking for an inactive or cancelled event");
            }
            if (event.getEventDate() != null && event.getEventDate().isBefore(LocalDateTime.now())) {
                throw new IllegalArgumentException("Cannot confirm booking for a past event");
            }
        }
        booking.setStatus(Booking.BookingStatus.CONFIRMED);
        booking.setPaymentDate(java.time.LocalDateTime.now());
        if (booking.getPaymentType() == null || booking.getPaymentType().isBlank()) {
            booking.setPaymentType("manual_staff_confirm");
        }
        bookingRepository.save(booking);
        return mapToDto(booking);
    }

    @Transactional
    public Map<String, Object> checkInTicket(String qrPayload, String bookingReference, String staffUsername) {
        String resolvedRef;
        boolean signatureVerified;

        if (qrPayload != null && !qrPayload.isBlank()) {
            if (!qrCodeService.verifyTicketPayload(qrPayload)) {
                if (securityAuditService != null) {
                    securityAuditService.logSuspiciousActivity(
                            "QR_INVALID_SIGNATURE",
                            staffUsername != null ? staffUsername : "gate",
                            "Tampered or forged QR payload rejected at check-in");
                }
                throw new IllegalArgumentException("Invalid or tampered QR ticket signature");
            }
            resolvedRef = qrCodeService.extractBookingReference(qrPayload);
            if (resolvedRef == null || resolvedRef.isBlank()) {
                throw new IllegalArgumentException("QR payload missing booking reference");
            }
            signatureVerified = true;
        } else if (bookingReference != null && !bookingReference.isBlank()) {
            resolvedRef = bookingReference.trim();
            signatureVerified = false;
        } else {
            throw new IllegalArgumentException("Either qrPayload or bookingReference is required");
        }

        Booking booking = bookingRepository.findByBookingReferenceForUpdate(resolvedRef)
                .orElseThrow(() -> new com.example.ticketbooking.exception.ResourceNotFoundException(
                        "Booking not found: " + resolvedRef));

        if (booking.getEvent() != null && booking.getEvent().getStatus() == Event.EventStatus.CANCELLED) {
            throw new IllegalStateException("Cannot check in ticket for a CANCELLED event");
        }
        if (booking.getStatus() == Booking.BookingStatus.COMPLETED) {
            String when = booking.getCheckedInAt() != null ? " at " + booking.getCheckedInAt() : "";
            throw new IllegalStateException("Ticket already checked in" + when);
        }
        if (booking.getStatus() == Booking.BookingStatus.PENDING) {
            throw new IllegalStateException("Cannot check in unpaid PENDING booking");
        }
        if (booking.getStatus() == Booking.BookingStatus.CANCELLED) {
            throw new IllegalStateException("Cannot check in CANCELLED booking");
        }
        if (booking.getStatus() != Booking.BookingStatus.CONFIRMED) {
            throw new IllegalStateException("Booking is not eligible for check-in");
        }

        LocalDateTime now = LocalDateTime.now();
        String actor = (staffUsername != null && !staffUsername.isBlank()) ? staffUsername : "cashier";
        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setCheckedInAt(now);
        booking.setCheckedInBy(actor);
        bookingRepository.save(booking);

        if (ticketingMetrics != null) {
            ticketingMetrics.recordGateCheckIn(signatureVerified);
        }
        if (securityAuditService != null) {
            securityAuditService.logAdminSecurityAction(
                    "TICKET_CHECKED_IN",
                    actor,
                    "ref=" + booking.getBookingReference() + ", signatureVerified=" + signatureVerified);
        }

        Map<String, Object> receipt = new java.util.LinkedHashMap<>();
        receipt.put("bookingReference", booking.getBookingReference());
        receipt.put("status", booking.getStatus().name());
        receipt.put("eventTitle", booking.getEvent() != null ? booking.getEvent().getTitle() : null);
        receipt.put("venue", booking.getEvent() != null ? booking.getEvent().getVenue() : null);
        receipt.put("attendeeName", booking.getUser() != null ? booking.getUser().getFullName() : null);
        receipt.put("numberOfTickets", booking.getNumberOfTickets());
        receipt.put("checkedInAt", now);
        receipt.put("checkedInBy", actor);
        receipt.put("signatureVerified", signatureVerified);
        return receipt;
    }

    private BookingResponseDTO mapToDto(Booking booking) {
        BookingResponseDTO dto = new BookingResponseDTO();
        dto.setId(booking.getId());
        dto.setBookingReference(booking.getBookingReference());
        Event event = booking.getEvent();
        dto.setEventTitle(event != null ? event.getTitle() : null);
        dto.setVenue(event != null ? event.getVenue() : null);
        dto.setEventDate(event != null ? event.getEventDate() : null);
        dto.setNumberOfTickets(booking.getNumberOfTickets());
        dto.setTotalAmount(booking.getTotalAmount() != null ? booking.getTotalAmount().doubleValue() : null);
        dto.setStatus(booking.getStatus() != null ? booking.getStatus().toString() : null);
        dto.setImageUrl(event != null ? event.getImageUrl() : null);
        dto.setSnapToken(booking.getSnapToken());
        dto.setBookingDate(booking.getBookingDate());
        dto.setCheckedInAt(booking.getCheckedInAt());
        dto.setCheckedInBy(booking.getCheckedInBy());
        return dto;
    }

    private String generateBookingReference() {
        return "BK" + System.currentTimeMillis() + "-"
                + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
