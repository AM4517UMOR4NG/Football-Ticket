package com.example.ticketbooking.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LeagueEntityTest {

    @Test
    void defaultsStatusesAndToStringExclusionWork() {
        League league = new League();
        assertEquals(League.LeagueStatus.ACTIVE, league.getStatus());
        assertNotNull(league.getCreatedAt());
        assertNotNull(league.getUpdatedAt());

        league.setId(1L);
        league.setName("Premier League");
        league.setCountry("England");
        league.setFoundedYear(1992);
        league.setTotalTeams(20);
        league.setStatus(League.LeagueStatus.SEASON_ENDED);

        assertEquals("Premier League", league.getName());
        assertEquals(League.LeagueStatus.SEASON_ENDED, league.getStatus());
        assertFalse(league.toString().contains("events="));
        assertEquals(3, League.LeagueStatus.values().length);
    }
}
