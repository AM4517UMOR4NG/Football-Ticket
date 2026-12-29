package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.League;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeagueServiceImplTest {

    @Mock
    private LeagueRepository leagueRepository;

    @Mock
    private WishlistRepository wishlistRepository;

    @Mock
    private BookingRepository bookingRepository;

    private LeagueServiceImpl leagueService;

    @BeforeEach
    void setUp() {
        leagueService = new LeagueServiceImpl(leagueRepository, wishlistRepository, bookingRepository);
    }

    @Test
    void createsUpdatesAndDeletesLeagueWithWishlistCleanup() {
        LeagueDTO createDto = new LeagueDTO(null, "Eredivisie", "Dutch top flight", "Netherlands",
                1956, null, null, 18, "August", "May", "ACTIVE", null, null);

        when(leagueRepository.findByName("Eredivisie")).thenReturn(Optional.empty());
        when(leagueRepository.save(any(League.class))).thenAnswer(inv -> {
            League l = inv.getArgument(0);
            l.setId(10L);
            return l;
        });

        LeagueDTO created = leagueService.createLeague(createDto);
        assertThat(created.id()).isEqualTo(10L);
        assertThat(created.name()).isEqualTo("Eredivisie");
        assertThat(created.status()).isEqualTo("ACTIVE");

        League existing = new League();
        existing.setId(10L);
        existing.setName("Eredivisie");
        existing.setCountry("Netherlands");
        Event childEvent = new Event();
        childEvent.setId(99L);
        existing.setEvents(List.of(childEvent));

        when(leagueRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(bookingRepository.existsByEvent_Id(99L)).thenReturn(false);
        leagueService.deleteLeague(10L);

        verify(wishlistRepository).deleteByEvent_Id(99L);
        verify(wishlistRepository).flush();
        verify(leagueRepository).delete(existing);
    }

    @Test
    void blocksDeletingLeagueWhenChildEventHasBookings() {
        League bookedLeague = new League();
        bookedLeague.setId(11L);
        bookedLeague.setName("Liga 1");
        Event bookedEvent = new Event();
        bookedEvent.setId(101L);
        bookedLeague.setEvents(List.of(bookedEvent));

        when(leagueRepository.findById(11L)).thenReturn(Optional.of(bookedLeague));
        when(bookingRepository.existsByEvent_Id(101L)).thenReturn(true);

        assertThatThrownBy(() -> leagueService.deleteLeague(11L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("existing bookings");
        verify(leagueRepository, never()).delete(bookedLeague);
    }

    @Test
    void rejectsDuplicateNameBlankFieldsAndMissingLeague() {
        League existing = new League();
        existing.setId(1L);
        existing.setName("Premier League");

        LeagueDTO duplicate = new LeagueDTO(null, "Premier League", null, "England",
                1992, null, null, 20, null, null, "ACTIVE", null, null);
        when(leagueRepository.findByName("Premier League")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> leagueService.createLeague(duplicate))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already exists");

        LeagueDTO blankCountry = new LeagueDTO(null, "New League", null, "   ",
                2000, null, null, 16, null, null, "ACTIVE", null, null);
        assertThatThrownBy(() -> leagueService.createLeague(blankCountry))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("country");

        when(leagueRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> leagueService.getLeagueById(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
