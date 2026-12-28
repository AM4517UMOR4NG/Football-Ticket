package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/cashier/dashboard")
@PreAuthorize("hasAnyRole('CASHIER', 'ADMIN')")
@RequiredArgsConstructor
public class CashierDashboardController {

    private static final Logger logger = LoggerFactory.getLogger(CashierDashboardController.class);
    private final BookingRepository bookingRepository;

    @GetMapping("/bookings")
    @Transactional(readOnly = true)
    public List<BookingDTO> getAllBookings() {
        List<Booking> bookings = bookingRepository.findAll();
        return bookings.stream().map(this::convertToDto).collect(Collectors.toList());
    }

    @GetMapping("/test")
    public java.util.Map<String, String> testEndpoint() {
        return java.util.Map.of("status", "ok", "service", "cashier-dashboard");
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
        return dto;
    }
}