package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/cashier/dashboard")
@PreAuthorize("hasAnyRole('CASHIER', 'ADMIN')")
@RequiredArgsConstructor
public class CashierDashboardController {

    private static final Logger logger = LoggerFactory.getLogger(CashierDashboardController.class);
    private final BookingRepository bookingRepository;
    private final BookingService bookingService;
    private final com.example.ticketbooking.service.BookingExportService bookingExportService;

    @GetMapping("/bookings")
    @Transactional(readOnly = true)
    public List<BookingDTO> getAllBookings() {
        List<Booking> bookings = bookingRepository.findAll();
        return bookings.stream().map(this::convertToDto).collect(Collectors.toList());
    }

    @GetMapping("/test")
    public Map<String, String> testEndpoint() {
        return Map.of("status", "ok", "service", "cashier-dashboard");
    }

    @GetMapping("/bookings/{bookingReference}")
    @Transactional(readOnly = true)
    public BookingDTO getBookingByReference(@PathVariable String bookingReference) {
        return bookingRepository.findByBookingReference(bookingReference)
                .map(this::convertToDto)
                .orElse(null);
    }

    @GetMapping("/bookings/status/{status}")
    @Transactional(readOnly = true)
    public List<BookingDTO> getBookingsByStatus(@PathVariable String status) {
        try {
            Booking.BookingStatus bookingStatus = Booking.BookingStatus.valueOf(status.trim().toUpperCase());
            List<Booking> bookings = bookingRepository.findByStatus(bookingStatus);
            return bookings.stream().map(this::convertToDto).collect(Collectors.toList());
        } catch (IllegalArgumentException ex) {
            logger.warn("Invalid booking status filter requested: {}", status);
            return java.util.Collections.emptyList();
        }
    }

    @GetMapping(value = "/bookings/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportBookingsCsv(@RequestParam(required = false) String status) {
        String csv = bookingExportService.exportBookingsCsv(status);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"cashier-bookings.csv\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /**
     * Stadium gate check-in endpoint supporting HMAC-signed QR payloads or manual booking references.
     * Prevents double entry via PESSIMISTIC_WRITE row locking and COMPLETED terminal status enforcement.
     */
    @PostMapping("/check-in")
    public ResponseEntity<?> checkInTicket(@RequestBody(required = false) Map<String, String> request) {
        if (request == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Request body is required"));
        }
        String qrPayload = request.get("qrPayload");
        String bookingReference = request.get("bookingReference");
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String staffUsername = auth != null ? auth.getName() : "cashier";

        try {
            Map<String, Object> receipt = bookingService.checkInTicket(qrPayload, bookingReference, staffUsername);
            return ResponseEntity.ok(receipt);
        } catch (ResourceNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    private BookingDTO convertToDto(Booking booking) {
        BookingDTO dto = new BookingDTO();
        dto.setId(booking.getId());
        dto.setBookingReference(booking.getBookingReference());
        if (booking.getEvent() != null) {
            dto.setEventTitle(booking.getEvent().getTitle());
        }
        dto.setNumberOfTickets(booking.getNumberOfTickets());
        dto.setTotalAmount(booking.getTotalAmount());
        if (booking.getStatus() != null) {
            dto.setStatus(booking.getStatus().name());
        }
        dto.setBookingDate(booking.getBookingDate());
        dto.setCheckedInAt(booking.getCheckedInAt());
        dto.setCheckedInBy(booking.getCheckedInBy());
        return dto;
    }
}