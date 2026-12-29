package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.UserDTO;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import com.example.ticketbooking.dto.BookingAdminDTO;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final WishlistRepository wishlistRepository;
    private final com.example.ticketbooking.service.BookingExportService bookingExportService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.example.ticketbooking.security.SecurityAuditService securityAuditService;

    // User Analytics & Management
    @GetMapping("/users")
    @Transactional(readOnly = true)
    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream().map(this::convertToUserDto).collect(Collectors.toList());
    }

    @GetMapping("/admins")
    @Transactional(readOnly = true)
    public List<UserDTO> getAllAdmins() {
        return userRepository.findByRole("ADMIN").stream().map(this::convertToUserDto).collect(Collectors.toList());
    }

    @GetMapping("/cashiers")
    @Transactional(readOnly = true)
    public List<UserDTO> getAllCashiers() {
        return userRepository.findByRole("CASHIER").stream().map(this::convertToUserDto).collect(Collectors.toList());
    }

    @GetMapping("/users/{id}")
    @Transactional(readOnly = true)
    public UserDTO getUser(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return convertToUserDto(user);
    }

    @GetMapping("/users/stats")
    @Transactional(readOnly = true)
    public Map<String, Object> getUserStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", userRepository.count());
        stats.put("admins", userRepository.countByRole("ADMIN"));
        stats.put("cashiers", userRepository.countByRole("CASHIER"));
        return stats;
    }

    @DeleteMapping("/users/{id}")
    @Transactional
    public ResponseEntity<?> deleteUser(@PathVariable Long id) {
        User target = userRepository.findById(id).orElse(null);
        if (target == null) {
            return ResponseEntity.notFound().build();
        }
        if ("ADMIN".equalsIgnoreCase(target.getRole())) {
            return ResponseEntity.status(403).body(Map.of("error", "Cannot delete an ADMIN account"));
        }
        List<Booking> userBookings = bookingRepository.findByUser_Id(id);
        boolean hasPaidHistory = userBookings.stream().anyMatch(b ->
                b.getStatus() == Booking.BookingStatus.CONFIRMED
                        || b.getStatus() == Booking.BookingStatus.COMPLETED);
        if (hasPaidHistory) {
            return ResponseEntity.status(409).body(Map.of(
                    "error",
                    "Cannot delete account with confirmed or completed paid bookings. Preserve financial history or cancel pending orders first."));
        }
        wishlistRepository.deleteByUser_Id(id);
        wishlistRepository.flush();
        for (Booking booking : userBookings) {
            restoreSeatsIfActive(booking);
        }
        userRepository.delete(target);
        if (securityAuditService != null) {
            org.springframework.security.core.Authentication auth =
                    org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String actor = auth != null ? auth.getName() : "admin";
            securityAuditService.logAdminSecurityAction(
                    "USER_DELETED", actor, "Deleted user id=" + id + ", username=" + target.getUsername());
        }
        return ResponseEntity.ok().build();
    }

    // Booking Analytics & Management
    @GetMapping("/bookings")
    @Transactional(readOnly = true)
    public java.util.List<BookingAdminDTO> getAllBookings() {
        java.util.List<Booking> bookings = bookingRepository.findAll();
        java.util.List<BookingAdminDTO> dtos = new ArrayList<>();
        for (Booking booking : bookings) {
            if (booking.getUser() == null || booking.getEvent() == null)
                continue;
            BookingAdminDTO dto = new BookingAdminDTO();
            dto.id = booking.getId();
            dto.bookingReference = booking.getBookingReference();
            dto.userId = booking.getUser().getId();
            dto.username = booking.getUser().getUsername();
            dto.eventId = booking.getEvent().getId();
            dto.eventTitle = booking.getEvent().getTitle();
            dto.numberOfTickets = booking.getNumberOfTickets();
            dto.totalAmount = booking.getTotalAmount();
            dto.status = booking.getStatus() != null ? booking.getStatus().name() : null;
            dto.bookingDate = booking.getBookingDate();
            dtos.add(dto);
        }
        return dtos;
    }

    @GetMapping("/bookings/stats")
    @Transactional(readOnly = true)
    public Map<String, Object> getBookingStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("total", bookingRepository.count());
        stats.put("confirmed", bookingRepository.countByStatus(Booking.BookingStatus.CONFIRMED));
        stats.put("cancelled", bookingRepository.countByStatus(Booking.BookingStatus.CANCELLED));
        stats.put("completed", bookingRepository.countByStatus(Booking.BookingStatus.COMPLETED));
        return stats;
    }

    @GetMapping(value = "/bookings/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportBookingsCsv(@RequestParam(required = false) String status) {
        String csv = bookingExportService.exportBookingsCsv(status);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"footballtix-bookings.csv\"")
                .contentType(org.springframework.http.MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @DeleteMapping("/bookings/{id}")
    @Transactional
    public ResponseEntity<?> deleteBooking(@PathVariable Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id).orElse(null);
        if (booking == null)
            return ResponseEntity.notFound().build();
        String ref = booking.getBookingReference();
        restoreSeatsIfActive(booking);
        bookingRepository.delete(booking);
        if (securityAuditService != null) {
            org.springframework.security.core.Authentication auth =
                    org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String actor = auth != null ? auth.getName() : "admin";
            securityAuditService.logAdminSecurityAction(
                    "BOOKING_DELETED", actor, "Deleted booking id=" + id + ", ref=" + ref);
        }
        return ResponseEntity.ok().build();
    }

    private void restoreSeatsIfActive(Booking booking) {
        if ((booking.getStatus() == Booking.BookingStatus.PENDING
                || booking.getStatus() == Booking.BookingStatus.CONFIRMED)
                && booking.getEvent() != null
                && booking.getEvent().getId() != null
                && booking.getNumberOfTickets() != null) {
            Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId()).orElse(null);
            if (event != null) {
                int restoredSeats = Math.min(event.getTotalSeats(),
                        event.getAvailableSeats() + booking.getNumberOfTickets());
                event.setAvailableSeats(restoredSeats);
                eventRepository.save(event);
            }
        }
    }

    private UserDTO convertToUserDto(User user) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setFullName(user.getFullName());
        dto.setPhone(user.getPhone());
        dto.setAddress(user.getAddress());
        dto.setRole(user.getRole());
        dto.setCreatedAt(user.getCreatedAt());
        return dto;
    }
}
