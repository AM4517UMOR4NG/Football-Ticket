package com.example.ticketbooking.dto;

import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.entity.Wishlist;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class DtoMappingTest {

    @Test
    void eventDtoConvenienceConstructorSetsAvailableSeatsAndActiveStatus() {
        LocalDateTime date = LocalDateTime.now().plusDays(7);
        EventDTO dto = new EventDTO(1L, "Match", "Desc", "Venue", date, 500, new BigDecimal("150000"), "/img.jpg", 2L);

        assertEquals(500, dto.availableSeats());
        assertEquals("ACTIVE", dto.status());
        assertNull(dto.leagueName());
    }

    @Test
    void wishlistDtoFromEntityCopiesUserAndEventFields() {
        User user = new User();
        user.setId(3L);
        user.setUsername("fan3");

        Event event = new Event();
        event.setId(9L);
        event.setTitle("Derby");
        event.setVenue("San Siro");
        event.setEventDate(LocalDateTime.now().plusDays(10));
        event.setImageUrl("https://cdn.example.com/derby.jpg");

        Wishlist wishlist = new Wishlist();
        wishlist.setId(42L);
        wishlist.setUser(user);
        wishlist.setEvent(event);
        wishlist.setNotifyOnPriceDrop(true);
        wishlist.setNotifyBeforeEvent(false);

        WishlistDTO dto = WishlistDTO.fromEntity(wishlist);
        assertEquals(42L, dto.id());
        assertEquals(3L, dto.userId());
        assertEquals("fan3", dto.username());
        assertEquals(9L, dto.eventId());
        assertEquals("Derby", dto.eventTitle());
        assertEquals(Boolean.TRUE, dto.notifyOnPriceDrop());
        assertEquals(Boolean.FALSE, dto.notifyBeforeEvent());
    }

    @Test
    void dashboardAndProfileDtosPreserveAssignedFields() {
        BookingDTO bookingDto = new BookingDTO();
        bookingDto.setBookingReference("BK-1");
        bookingDto.setCheckedInBy("cashier1");
        assertEquals("BK-1", bookingDto.getBookingReference());
        assertEquals("cashier1", bookingDto.getCheckedInBy());

        CashierDashboardDTO cashierDto = new CashierDashboardDTO();
        cashierDto.setBookingReference("BK-2");
        cashierDto.setNumberOfTickets(2);
        assertEquals("BK-2", cashierDto.getBookingReference());
        assertEquals(2, cashierDto.getNumberOfTickets());

        UserProfileDTO profile = new UserProfileDTO(
                1L, "alice", "alice@example.com", "Alice", "USER", "0812", "Jakarta", LocalDateTime.now());
        assertEquals("alice", profile.username());
        assertEquals("USER", profile.role());
    }
}
