package com.example.ticketbooking.repository;

import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.League;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EventRepositoryTest {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private LeagueRepository leagueRepository;

    @Test
    void pessimisticLockLeagueFetchUpcomingAndSearchQueriesWork() {
        League league = new League();
        league.setName("JPA Primeira Liga");
        league.setCountry("Portugal");
        league.setStatus(League.LeagueStatus.ACTIVE);
        league = leagueRepository.saveAndFlush(league);

        Event future = new Event();
        future.setTitle("JPA Benfica vs Porto");
        future.setVenue("Estadio da Luz");
        future.setEventDate(LocalDateTime.now().plusDays(15));
        future.setTotalSeats(60000);
        future.setAvailableSeats(59000);
        future.setPrice(new BigDecimal("650000.00"));
        future.setStatus(Event.EventStatus.ACTIVE);
        future.setLeague(league);
        future = eventRepository.saveAndFlush(future);

        Event past = new Event();
        past.setTitle("JPA Past Friendly");
        past.setVenue("Estadio Jose Alvalade");
        past.setEventDate(LocalDateTime.now().minusDays(5));
        past.setTotalSeats(40000);
        past.setAvailableSeats(0);
        past.setPrice(new BigDecimal("300000.00"));
        past.setStatus(Event.EventStatus.COMPLETED);
        past.setLeague(league);
        past = eventRepository.saveAndFlush(past);

        assertThat(eventRepository.findByIdForUpdate(future.getId())).isPresent();
        assertThat(eventRepository.findByIdWithLeague(future.getId())).isPresent()
                .get().extracting(e -> e.getLeague().getName()).isEqualTo("JPA Primeira Liga");
        assertThat(eventRepository.findAllWithLeague())
                .extracting(Event::getTitle).contains("JPA Benfica vs Porto");
        assertThat(eventRepository.findUpcomingEvents(LocalDateTime.now(), Event.EventStatus.ACTIVE))
                .extracting(Event::getId).contains(future.getId()).doesNotContain(past.getId());
        assertThat(eventRepository.findByVenueContainingIgnoreCase("da luz"))
                .extracting(Event::getId).contains(future.getId());
        assertThat(eventRepository.findByTitleContainingIgnoreCase("benfica"))
                .extracting(Event::getId).contains(future.getId());
        assertThat(eventRepository.countByStatus(Event.EventStatus.COMPLETED)).isGreaterThanOrEqualTo(1L);
        assertThat(eventRepository.countByEventDateAfter(LocalDateTime.now())).isGreaterThanOrEqualTo(1L);
    }
}
