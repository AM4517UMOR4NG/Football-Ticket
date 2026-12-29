package com.example.ticketbooking.config;

import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.service.EventService;
import com.example.ticketbooking.service.LeagueService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataInitializerTest {

    @Mock
    private EventService eventService;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private LeagueService leagueService;

    @Mock
    private LeagueRepository leagueRepository;

    @Test
    void skipsSeedingWhenLeaguesAndEventsAlreadyExist() throws Exception {
        DataInitializer initializer = new DataInitializer(eventService, eventRepository, leagueService, leagueRepository);
        when(leagueRepository.count()).thenReturn(6L);
        when(eventRepository.count()).thenReturn(12L);

        initializer.run();

        verify(leagueService, never()).createLeague(any(LeagueDTO.class));
        verify(eventService, never()).createEvent(any(EventDTO.class));
    }

    @Test
    void seedsDefaultLeaguesAndEventsWhenDatabaseIsEmpty() throws Exception {
        DataInitializer initializer = new DataInitializer(eventService, eventRepository, leagueService, leagueRepository);
        when(leagueRepository.count()).thenReturn(0L);
        when(eventRepository.count()).thenReturn(0L);
        when(leagueRepository.findByName(anyString())).thenReturn(Optional.empty());

        initializer.run();

        verify(leagueService, times(6)).createLeague(any(LeagueDTO.class));
        verify(eventService, times(12)).createEvent(any(EventDTO.class));
    }
}
