package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.service.EventService;
import com.example.ticketbooking.service.LeagueService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AboutControllerTest {

    @Mock
    private EventService eventService;

    @Mock
    private LeagueService leagueService;

    @InjectMocks
    private AboutController aboutController;

    @Test
    void getCompanyStatsReturnsCountsAndMetadata() {
        EventDTO event = new EventDTO(1L, "Match 1", "Desc", "Venue",
                LocalDateTime.now().plusDays(5), 100, new BigDecimal("100000"), null, 1L);
        LeagueDTO league = new LeagueDTO(1L, "Premier League", "Desc", "England",
                1992, null, null, 20, "August", "May", "ACTIVE", null, null);

        when(eventService.getAllEvents()).thenReturn(List.of(event));
        when(leagueService.getAllLeagues()).thenReturn(List.of(league, league));
        when(leagueService.getActiveLeagues()).thenReturn(List.of(league));

        ResponseEntity<Map<String, Object>> response = aboutController.getCompanyStats();

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().get("totalEvents"));
        assertEquals(2, response.getBody().get("totalLeagues"));
        assertEquals(1, response.getBody().get("activeLeagues"));
        assertTrue(response.getBody().containsKey("companyInfo"));
    }

    @Test
    void getCompanyStatsReturns500WhenServiceFails() {
        when(eventService.getAllEvents()).thenThrow(new RuntimeException("db down"));

        ResponseEntity<Map<String, Object>> response = aboutController.getCompanyStats();
        assertEquals(500, response.getStatusCode().value());
    }

    @Test
    void getTeamInfoAndValuesReturnExpectedCollections() {
        ResponseEntity<Map<String, Object>> teamRes = aboutController.getTeamInfo();
        assertEquals(200, teamRes.getStatusCode().value());
        assertEquals(4, teamRes.getBody().get("totalMembers"));

        ResponseEntity<Map<String, Object>> valuesRes = aboutController.getCompanyValues();
        assertEquals(200, valuesRes.getStatusCode().value());
        assertTrue(valuesRes.getBody().containsKey("values"));
    }
}
