package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingExportServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    private BookingExportService exportService;

    @BeforeEach
    void setUp() {
        exportService = new BookingExportService(bookingRepository);
    }

    @Test
    void exportsSanitizedCsvWithCheckInMetadataAndFormulaProtection() {
        User fan = new User();
        fan.setUsername("=cmd|evil");

        Event event = new Event();
        event.setTitle("Derby, Final");
        event.setVenue("Main Stadium");

        Booking booking = new Booking();
        booking.setBookingReference("BK-CSV-001");
        booking.setUser(fan);
        booking.setEvent(event);
        booking.setNumberOfTickets(2);
        booking.setTotalAmount(new BigDecimal("500000.00"));
        booking.setStatus(Booking.BookingStatus.COMPLETED);
        booking.setPaymentType("qris");
        booking.setBookingDate(LocalDateTime.of(2026, 12, 28, 18, 0));
        booking.setCheckedInAt(LocalDateTime.of(2026, 12, 28, 19, 30));
        booking.setCheckedInBy("cashier1");

        when(bookingRepository.findAll()).thenReturn(List.of(booking));

        String csv = exportService.exportBookingsCsv(null);
        String[] lines = csv.split("\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).startsWith("booking_reference,username,event_title");
        assertThat(lines[1]).contains("'=cmd|evil");
        assertThat(lines[1]).contains("\"Derby, Final\"");
        assertThat(lines[1]).contains("COMPLETED");
        assertThat(lines[1]).contains("cashier1");
    }

    @Test
    void filtersByStatusAndRejectsUnknownStatus() {
        when(bookingRepository.findByStatus(Booking.BookingStatus.CONFIRMED)).thenReturn(List.of());
        String csv = exportService.exportBookingsCsv("confirmed");
        assertThat(csv.trim().split("\n")).hasSize(1);

        assertThatThrownBy(() -> exportService.exportBookingsCsv("INVALID_STATUS"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid booking status");
    }
}
