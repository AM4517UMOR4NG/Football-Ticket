package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.repository.BookingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingExportServiceEdgeCaseTest {

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private BookingExportService exportService;

    @Test
    void handlesSparseBookingWithNullUserEventDatesAndWhitespaceFilter() {
        Booking sparse = new Booking();
        sparse.setBookingReference("BK-SPARSE");
        sparse.setBookingDate(null);
        sparse.setStatus(null);
        sparse.setTotalAmount(null);

        when(bookingRepository.findAll()).thenReturn(List.of(sparse));

        String csv = exportService.exportBookingsCsv("   ");
        String[] lines = csv.split("\n");

        assertEquals(2, lines.length);
        assertTrue(lines[1].startsWith("BK-SPARSE,"));
        verify(bookingRepository).findAll();
    }

    @Test
    void acceptsLowercaseStatusFilterAndRejectsUnknownStatus() {
        when(bookingRepository.findByStatus(Booking.BookingStatus.COMPLETED)).thenReturn(List.of());

        String csv = exportService.exportBookingsCsv(" completed ");
        assertEquals(1, csv.split("\n").length);
        verify(bookingRepository).findByStatus(Booking.BookingStatus.COMPLETED);

        assertThrows(IllegalArgumentException.class, () -> exportService.exportBookingsCsv("UNKNOWN_STATE"));
    }
}
