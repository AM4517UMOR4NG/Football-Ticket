package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.BookingAdminDTO;
import com.example.ticketbooking.dto.UserDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import com.example.ticketbooking.service.BookingExportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminDashboardControllerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private WishlistRepository wishlistRepository;

    @Mock
    private BookingExportService bookingExportService;

    @InjectMocks
    private AdminDashboardController controller;

    @Test
    void userListingAndLookupHandleFoundAndMissingUsers() {
        User u = new User();
        u.setId(5L);
        u.setUsername("fan5");
        u.setEmail("fan5@example.com");
        u.setRole("USER");

        when(userRepository.findAll()).thenReturn(List.of(u));
        when(userRepository.findByRole("ADMIN")).thenReturn(List.of());
        when(userRepository.findByRole("CASHIER")).thenReturn(List.of());
        when(userRepository.findById(5L)).thenReturn(Optional.of(u));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals(1, controller.getAllUsers().size());
        assertTrue(controller.getAllAdmins().isEmpty());
        assertTrue(controller.getAllCashiers().isEmpty());

        UserDTO dto = controller.getUser(5L);
        assertEquals("fan5", dto.getUsername());
        assertThrows(ResourceNotFoundException.class, () -> controller.getUser(99L));
    }

    @Test
    void deleteUserBlocksAdminDeletionAndRestoresSeatsForRegularUser() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(404, controller.deleteUser(404L).getStatusCode().value());

        User admin = new User();
        admin.setId(1L);
        admin.setRole("ADMIN");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        assertEquals(403, controller.deleteUser(1L).getStatusCode().value());

        User fan = new User();
        fan.setId(2L);
        fan.setRole("USER");
        Event event = new Event();
        event.setId(10L);
        event.setTotalSeats(100);
        event.setAvailableSeats(95);

        Booking pending = new Booking();
        pending.setStatus(Booking.BookingStatus.PENDING);
        pending.setEvent(event);
        pending.setNumberOfTickets(3);

        when(userRepository.findById(2L)).thenReturn(Optional.of(fan));
        when(bookingRepository.findByUser_Id(2L)).thenReturn(List.of(pending));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        assertEquals(200, controller.deleteUser(2L).getStatusCode().value());
        assertEquals(98, event.getAvailableSeats());
        verify(wishlistRepository).deleteByUser_Id(2L);
        verify(userRepository).delete(fan);

        User payingFan = new User();
        payingFan.setId(3L);
        payingFan.setRole("USER");
        Booking confirmed = new Booking();
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);
        confirmed.setEvent(event);
        confirmed.setNumberOfTickets(2);

        when(userRepository.findById(3L)).thenReturn(Optional.of(payingFan));
        when(bookingRepository.findByUser_Id(3L)).thenReturn(List.of(confirmed));

        ResponseEntity<?> conflictRes = controller.deleteUser(3L);
        assertEquals(409, conflictRes.getStatusCode().value());
        verify(userRepository, never()).delete(payingFan);
    }

    @Test
    void bookingsListingStatsExportAndDeletionWork() {
        User u = new User();
        u.setId(2L);
        u.setUsername("fan2");
        Event e = new Event();
        e.setId(10L);
        e.setTitle("Derby");
        e.setTotalSeats(50);
        e.setAvailableSeats(48);

        Booking valid = new Booking();
        valid.setId(1L);
        valid.setBookingReference("BK-1");
        valid.setUser(u);
        valid.setEvent(e);
        valid.setNumberOfTickets(2);
        valid.setTotalAmount(new BigDecimal("200000"));
        valid.setStatus(Booking.BookingStatus.CONFIRMED);

        Booking orphan = new Booking();
        orphan.setId(2L);

        when(bookingRepository.findAll()).thenReturn(List.of(valid, orphan));
        List<BookingAdminDTO> list = controller.getAllBookings();
        assertEquals(1, list.size());
        assertEquals("BK-1", list.get(0).bookingReference);

        when(bookingRepository.count()).thenReturn(1L);
        when(bookingRepository.countByStatus(Booking.BookingStatus.CONFIRMED)).thenReturn(1L);
        Map<String, Object> stats = controller.getBookingStats();
        assertEquals(1L, stats.get("confirmed"));

        when(bookingExportService.exportBookingsCsv("CONFIRMED")).thenReturn("header\nrow\n");
        ResponseEntity<byte[]> csvRes = controller.exportBookingsCsv("CONFIRMED");
        assertEquals(200, csvRes.getStatusCode().value());
        assertTrue(csvRes.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION).contains("footballtix-bookings.csv"));
        assertEquals("header\nrow\n", new String(csvRes.getBody(), StandardCharsets.UTF_8));

        when(bookingRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(valid));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(e));
        assertEquals(200, controller.deleteBooking(1L).getStatusCode().value());
        assertEquals(50, e.getAvailableSeats());
        verify(bookingRepository).delete(valid);
    }
}
