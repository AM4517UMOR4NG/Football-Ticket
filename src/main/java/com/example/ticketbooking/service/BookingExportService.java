package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.util.CsvSanitizer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Generates RFC-4180 CSV booking and gate check-in exports sanitized against CSV formula injection.
 */
@Service
@RequiredArgsConstructor
public class BookingExportService {

    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String HEADER =
            "booking_reference,username,event_title,venue,number_of_tickets,total_amount,status,payment_type,booking_date,checked_in_at,checked_in_by";

    private final BookingRepository bookingRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.ticketbooking.metrics.TicketingMetrics ticketingMetrics;

    @Transactional(readOnly = true)
    public String exportBookingsCsv(String statusFilter) {
        List<Booking> bookings = resolveBookings(statusFilter);
        StringBuilder csv = new StringBuilder(256 + bookings.size() * 96);
        csv.append(HEADER).append('\n');

        for (Booking booking : bookings) {
            csv.append(CsvSanitizer.escapeCell(booking.getBookingReference())).append(',')
                    .append(CsvSanitizer.escapeCell(booking.getUser() != null ? booking.getUser().getUsername() : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getEvent() != null ? booking.getEvent().getTitle() : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getEvent() != null ? booking.getEvent().getVenue() : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getNumberOfTickets()))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getTotalAmount()))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getStatus() != null ? booking.getStatus().name() : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getPaymentType()))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getBookingDate() != null
                            ? booking.getBookingDate().format(ISO_FORMATTER) : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getCheckedInAt() != null
                            ? booking.getCheckedInAt().format(ISO_FORMATTER) : ""))
                    .append(',')
                    .append(CsvSanitizer.escapeCell(booking.getCheckedInBy()))
                    .append('\n');
        }
        if (ticketingMetrics != null) {
            ticketingMetrics.recordCsvExport();
        }
        return csv.toString();
    }

    private List<Booking> resolveBookings(String statusFilter) {
        if (statusFilter == null || statusFilter.isBlank()) {
            return bookingRepository.findAll();
        }
        try {
            Booking.BookingStatus status = Booking.BookingStatus.valueOf(statusFilter.trim().toUpperCase(Locale.ROOT));
            return bookingRepository.findByStatus(status);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid booking status filter: " + statusFilter);
        }
    }
}
