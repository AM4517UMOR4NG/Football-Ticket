package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.League;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private LeagueRepository leagueRepository;
    @Mock
    private WishlistRepository wishlistRepository;
    @Mock
    private BookingRepository bookingRepository;

    private EventServiceImpl eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventServiceImpl(eventRepository, leagueRepository, wishlistRepository, bookingRepository);
    }

    @Test
    void updatesEventPreservingBookedSeatsAndRejectsShrinkingBelowBooked() {
        Event existing = new Event();
        existing.setId(1L);
        existing.setTitle("Derby");
        existing.setVenue("Main Arena");
        existing.setEventDate(LocalDateTime.now().plusDays(10));
        existing.setTotalSeats(100);
        existing.setAvailableSeats(60); // 40 booked
        existing.setPrice(new BigDecimal("250000.00"));
        existing.setStatus(Event.EventStatus.ACTIVE);

        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(existing));

        EventDTO shrink = new EventDTO(1L, "Derby", "Desc", "Main Arena",
                existing.getEventDate(), 30, existing.getPrice(), null, null);
        assertThatThrownBy(() -> eventService.updateEvent(1L, shrink))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already booked");

        EventDTO expand = new EventDTO(1L, "Derby Final", "Updated", "Main Arena",
                existing.getEventDate(), 120, existing.getPrice(), null, null);
        eventService.updateEvent(1L, expand);

        ArgumentCaptor<Event> captor = ArgumentCaptor.forClass(Event.class);
        verify(eventRepository).save(captor.capture());
        assertThat(captor.getValue().getTotalSeats()).isEqualTo(120);
        assertThat(captor.getValue().getAvailableSeats()).isEqualTo(80);
    }

    @Test
    void filtersUpcomingEventsAndCleansWishlistsOnDelete() {
        League pl = new League();
        pl.setId(1L);
        pl.setName("Premier League");

        Event future = new Event();
        future.setId(2L);
        future.setTitle("Chelsea vs Arsenal");
        future.setVenue("Stamford Bridge");
        future.setEventDate(LocalDateTime.now().plusDays(5));
        future.setTotalSeats(100);
        future.setAvailableSeats(100);
        future.setPrice(new BigDecimal("500000"));
        future.setStatus(Event.EventStatus.ACTIVE);
        future.setLeague(pl);

        Event past = new Event();
        past.setId(3L);
        past.setTitle("Old Match");
        past.setVenue("Old Venue");
        past.setEventDate(LocalDateTime.now().minusDays(2));
        past.setTotalSeats(100);
        past.setAvailableSeats(100);
        past.setPrice(new BigDecimal("500000"));
        past.setStatus(Event.EventStatus.ACTIVE);

        when(eventRepository.findAllWithLeague()).thenReturn(List.of(future, past));
        List<EventDTO> upcoming = eventService.getUpcomingEvents();
        assertThat(upcoming).hasSize(1);
        assertThat(upcoming.get(0).title()).isEqualTo("Chelsea vs Arsenal");

        when(eventRepository.existsById(2L)).thenReturn(true);
        when(bookingRepository.existsByEvent_Id(2L)).thenReturn(false);
        eventService.deleteEvent(2L);
        verify(wishlistRepository).deleteByEvent_Id(2L);
        verify(wishlistRepository).flush();
        verify(eventRepository).deleteById(2L);

        when(eventRepository.existsById(3L)).thenReturn(true);
        when(bookingRepository.existsByEvent_Id(3L)).thenReturn(true);
        assertThatThrownBy(() -> eventService.deleteEvent(3L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("existing bookings");
        verify(eventRepository, never()).deleteById(3L);

        when(eventRepository.existsById(404L)).thenReturn(false);
        assertThatThrownBy(() -> eventService.deleteEvent(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void paginatesAndSortsEventsUsingAllowlistAndSizeClamping() {
        Event cheap = new Event();
        cheap.setId(1L);
        cheap.setTitle("Alpha FC vs Beta");
        cheap.setVenue("Venue A");
        cheap.setEventDate(LocalDateTime.now().plusDays(10));
        cheap.setTotalSeats(100);
        cheap.setAvailableSeats(80);
        cheap.setPrice(new BigDecimal("100000"));
        cheap.setStatus(Event.EventStatus.ACTIVE);

        Event expensive = new Event();
        expensive.setId(2L);
        expensive.setTitle("Zeta FC vs Gamma");
        expensive.setVenue("Venue B");
        expensive.setEventDate(LocalDateTime.now().plusDays(5));
        expensive.setTotalSeats(100);
        expensive.setAvailableSeats(20);
        expensive.setPrice(new BigDecimal("900000"));
        expensive.setStatus(Event.EventStatus.ACTIVE);

        when(eventRepository.findAllWithLeague()).thenReturn(List.of(cheap, expensive));

        var byPriceDesc = eventService.getPagedEvents(0, 1, "price", "desc", null, null, "ACTIVE");
        assertThat(byPriceDesc.totalItems()).isEqualTo(2);
        assertThat(byPriceDesc.totalPages()).isEqualTo(2);
        assertThat(byPriceDesc.hasNext()).isTrue();
        assertThat(byPriceDesc.hasPrevious()).isFalse();
        assertThat(byPriceDesc.items()).hasSize(1);
        assertThat(byPriceDesc.items().get(0).title()).isEqualTo("Zeta FC vs Gamma");

        // Unknown sortBy safely falls back to eventDate and size clamps to max 50
        var clamped = eventService.getPagedEvents(-3, 500, "DROP TABLE", "asc", null, null, null);
        assertThat(clamped.page()).isZero();
        assertThat(clamped.size()).isEqualTo(50);
        assertThat(clamped.sortBy()).isEqualTo("eventDate");
        assertThat(clamped.items().get(0).title()).isEqualTo("Zeta FC vs Gamma");
    }
}
