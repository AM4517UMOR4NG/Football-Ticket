package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.dto.PageResponseDTO;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.service.EventService;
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
class EventControllerTest {

    @Mock
    private EventService eventService;

    @InjectMocks
    private EventController controller;

    private EventDTO sampleEvent(Long id, BigDecimal price, int totalSeats, int availableSeats) {
        return new EventDTO(id, "Match " + id, "Desc", "Stadium",
                LocalDateTime.now().plusDays(id), totalSeats, availableSeats, price, null, 1L, "Premier League", "ACTIVE");
    }

    @Test
    void listingFeaturedPagedSearchAndStatsWork() {
        EventDTO e1 = sampleEvent(1L, new BigDecimal("100000"), 100, 80);
        EventDTO e2 = sampleEvent(2L, new BigDecimal("200000"), 200, 150);
        EventDTO e3 = sampleEvent(3L, new BigDecimal("300000"), 300, 200);
        EventDTO e4 = sampleEvent(4L, new BigDecimal("400000"), 400, 250);

        when(eventService.getAllEvents()).thenReturn(List.of(e1, e2));
        when(eventService.getUpcomingEvents()).thenReturn(List.of(e1, e2, e3, e4));
        when(eventService.getEventsByLeague("premier")).thenReturn(List.of(e1));
        when(eventService.searchEvents("Match", null, null, null)).thenReturn(List.of(e1));
        PageResponseDTO<EventDTO> page = new PageResponseDTO<>(
                List.of(e1), 0, 10, 1L, 1, false, false, "eventDate", "asc");
        when(eventService.getPagedEvents(0, 10, "eventDate", "asc", null, null, null)).thenReturn(page);

        assertEquals(2, controller.getAllEvents().getBody().size());
        assertEquals(3, controller.getFeaturedEvents().getBody().size());
        assertEquals(4, controller.getUpcomingEvents().getBody().size());
        assertEquals(1, controller.getEventsByLeague("premier").getBody().size());
        assertEquals(1, controller.searchEvents("Match", null, null, null).getBody().size());
        assertEquals(1, controller.getPagedEvents(0, 10, "eventDate", "asc", null, null, null).getBody().items().size());
        assertEquals(6, controller.getAvailableLeagues().getBody().size());

        ResponseEntity<Map<String, Object>> stats = controller.getEventStats();
        assertEquals(300, stats.getBody().get("totalSeats"));
        assertEquals(230, stats.getBody().get("availableSeats"));
        assertEquals(150000.0, stats.getBody().get("averagePrice"));
    }

    @Test
    void crudEndpointsReturnExpectedStatusCodes() {
        EventDTO e1 = sampleEvent(1L, new BigDecimal("100000"), 100, 100);
        when(eventService.getEventById(1L)).thenReturn(e1);
        when(eventService.getEventById(99L)).thenThrow(new ResourceNotFoundException("Not found"));

        assertEquals(200, controller.getEventById(1L).getStatusCode().value());
        assertEquals(404, controller.getEventById(99L).getStatusCode().value());

        ResponseEntity<?> created = controller.createEvent(e1);
        assertEquals(200, created.getStatusCode().value());
        assertInstanceOf(Map.class, created.getBody());
        assertEquals(200, controller.updateEvent(1L, e1).getStatusCode().value());
        assertEquals(200, controller.deleteEvent(1L).getStatusCode().value());

        doThrow(new ResourceNotFoundException("Missing")).when(eventService).updateEvent(99L, e1);
        assertEquals(404, controller.updateEvent(99L, e1).getStatusCode().value());

        doThrow(new ResourceNotFoundException("Missing")).when(eventService).deleteEvent(99L);
        assertEquals(404, controller.deleteEvent(99L).getStatusCode().value());

        doThrow(new IllegalStateException("Cannot delete event with existing bookings")).when(eventService).deleteEvent(50L);
        ResponseEntity<?> conflict = controller.deleteEvent(50L);
        assertEquals(409, conflict.getStatusCode().value());
        assertInstanceOf(Map.class, conflict.getBody());
    }
}
