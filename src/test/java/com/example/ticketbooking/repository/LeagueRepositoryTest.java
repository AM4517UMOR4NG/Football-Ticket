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
class LeagueRepositoryTest {

    @Autowired
    private LeagueRepository leagueRepository;

    @Autowired
    private EventRepository eventRepository;

    @Test
    void queriesByStatusCountryNameSearchAndEventCountWork() {
        League active = new League();
        active.setName("JPA Eredivisie Test");
        active.setCountry("Netherlands");
        active.setStatus(League.LeagueStatus.ACTIVE);
        active = leagueRepository.saveAndFlush(active);

        League inactive = new League();
        inactive.setName("JPA Archived Cup");
        inactive.setCountry("Belgium");
        inactive.setStatus(League.LeagueStatus.INACTIVE);
        inactive = leagueRepository.saveAndFlush(inactive);

        Event match = new Event();
        match.setTitle("Ajax vs PSV");
        match.setVenue("Johan Cruyff Arena");
        match.setEventDate(LocalDateTime.now().plusDays(10));
        match.setTotalSeats(50000);
        match.setAvailableSeats(50000);
        match.setPrice(new BigDecimal("400000.00"));
        match.setStatus(Event.EventStatus.ACTIVE);
        match.setLeague(active);
        eventRepository.saveAndFlush(match);

        assertThat(leagueRepository.findByName("JPA Eredivisie Test")).isPresent();
        assertThat(leagueRepository.findByCountry("Netherlands"))
                .extracting(League::getName).contains("JPA Eredivisie Test");
        assertThat(leagueRepository.findByStatus(League.LeagueStatus.INACTIVE))
                .extracting(League::getName).contains("JPA Archived Cup");
        assertThat(leagueRepository.findActiveLeagues())
                .extracting(League::getName).contains("JPA Eredivisie Test")
                .doesNotContain("JPA Archived Cup");
        assertThat(leagueRepository.searchLeagues("eredivisie"))
                .extracting(League::getId).contains(active.getId());
        assertThat(leagueRepository.countEventsByLeagueId(active.getId())).isEqualTo(1L);
    }
}
