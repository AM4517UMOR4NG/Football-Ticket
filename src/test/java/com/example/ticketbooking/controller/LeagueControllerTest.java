package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.service.LeagueService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LeagueControllerTest {

    @Mock
    private LeagueService leagueService;

    @InjectMocks
    private LeagueController controller;

    private LeagueDTO sampleLeague(Long id, String name) {
        return new LeagueDTO(id, name, "Desc", "England", 1992, null, null, 20, "Aug", "May", "ACTIVE", null, null);
    }

    @Test
    void queryEndpointsReturnExpectedListsAndMaps() {
        LeagueDTO pl = sampleLeague(1L, "Premier League");
        LeagueDTO eredivisie = sampleLeague(2L, "Eredivisie");
        when(leagueService.getAllLeagues()).thenReturn(List.of(pl));
        when(leagueService.getActiveLeagues()).thenReturn(List.of(pl, eredivisie));
        when(leagueService.getLeagueById(1L)).thenReturn(pl);
        when(leagueService.getLeagueById(99L)).thenThrow(new ResourceNotFoundException("Not found"));
        when(leagueService.getLeagueByName("Premier League")).thenReturn(pl);
        when(leagueService.getLeagueByName("Unknown")).thenThrow(new ResourceNotFoundException("Not found"));
        when(leagueService.getLeaguesByCountry("England")).thenReturn(List.of(pl));
        when(leagueService.searchLeagues("Prem")).thenReturn(List.of(pl));
        when(leagueService.getEventCountByLeague(1L)).thenReturn(3L);

        assertEquals(1, controller.getAllLeagues().getBody().size());
        assertEquals(2, controller.getActiveLeagues().getBody().size());
        assertEquals(200, controller.getLeagueById(1L).getStatusCode().value());
        assertEquals(404, controller.getLeagueById(99L).getStatusCode().value());
        assertEquals(200, controller.getLeagueByName("Premier League").getStatusCode().value());
        assertEquals(404, controller.getLeagueByName("Unknown").getStatusCode().value());
        assertEquals(1, controller.getLeaguesByCountry("England").getBody().size());
        assertEquals(1, controller.searchLeagues("Prem").getBody().size());
        assertEquals(3L, controller.getEventCountByLeague(1L).getBody().get("eventCount"));
        var map = controller.getAllLeaguesMap().getBody();
        assertEquals(2, map.size());
        assertTrue(map.containsKey("premier"));
        assertTrue(map.containsKey("eredivisie"));
    }

    @Test
    void adminCrudEndpointsHandleSuccessValidationAndNotFound() {
        LeagueDTO pl = sampleLeague(1L, "Premier League");
        when(leagueService.createLeague(pl)).thenReturn(pl);
        assertEquals(200, controller.createLeague(pl).getStatusCode().value());

        LeagueDTO dup = sampleLeague(2L, "Dup");
        when(leagueService.createLeague(dup)).thenThrow(new IllegalArgumentException("Duplicate"));
        assertEquals(400, controller.createLeague(dup).getStatusCode().value());

        when(leagueService.updateLeague(1L, pl)).thenReturn(pl);
        assertEquals(200, controller.updateLeague(1L, pl).getStatusCode().value());

        when(leagueService.updateLeague(99L, pl)).thenThrow(new ResourceNotFoundException("Missing"));
        assertEquals(404, controller.updateLeague(99L, pl).getStatusCode().value());

        assertEquals(204, controller.deleteLeague(1L).getStatusCode().value());
        doThrow(new ResourceNotFoundException("Missing")).when(leagueService).deleteLeague(99L);
        assertEquals(404, controller.deleteLeague(99L).getStatusCode().value());

        doThrow(new IllegalStateException("Cannot delete league with existing bookings")).when(leagueService).deleteLeague(50L);
        assertEquals(409, controller.deleteLeague(50L).getStatusCode().value());
    }
}
