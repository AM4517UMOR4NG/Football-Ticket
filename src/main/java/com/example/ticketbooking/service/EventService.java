package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.EventDTO;
import java.util.List;

public interface EventService {
    void createEvent(EventDTO eventDTO);
    void updateEvent(Long id, EventDTO eventDTO);
    void deleteEvent(Long id);

    List<EventDTO> getAllEvents();
    List<EventDTO> getUpcomingEvents();

    EventDTO getEventById(Long id);

    List<EventDTO> getEventsByLeague(String league);
    List<EventDTO> searchEvents(String query, String venue, String date);
    List<EventDTO> searchEvents(String query, String venue, String date, String league);
    com.example.ticketbooking.dto.PageResponseDTO<EventDTO> getPagedEvents(
            int page, int size, String sortBy, String sortDir, String league, String query, String status);
}
