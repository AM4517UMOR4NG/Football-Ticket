package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.service.LeagueService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

@RestController
@RequestMapping("/api/leagues")
@RequiredArgsConstructor
public class LeagueController {

    private static final Logger logger = LoggerFactory.getLogger(LeagueController.class);

    private final LeagueService leagueService;

    @GetMapping
    public ResponseEntity<List<LeagueDTO>> getAllLeagues() {
        try {
            List<LeagueDTO> leagues = leagueService.getAllLeagues();
            return ResponseEntity.ok(leagues);
        } catch (Exception e) {
            logger.error("Error fetching all leagues: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/active")
    public ResponseEntity<List<LeagueDTO>> getActiveLeagues() {
        try {
            List<LeagueDTO> leagues = leagueService.getActiveLeagues();
            return ResponseEntity.ok(leagues);
        } catch (Exception e) {
            logger.error("Error fetching active leagues: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<LeagueDTO> getLeagueById(@PathVariable Long id) {
        try {
            LeagueDTO league = leagueService.getLeagueById(id);
            return ResponseEntity.ok(league);
        } catch (ResourceNotFoundException e) {
            logger.warn("League not found with id {}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            logger.error("Error fetching league with id {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/name/{name}")
    public ResponseEntity<LeagueDTO> getLeagueByName(@PathVariable String name) {
        try {
            LeagueDTO league = leagueService.getLeagueByName(name);
            return ResponseEntity.ok(league);
        } catch (ResourceNotFoundException e) {
            logger.warn("League not found with name {}: {}", name, e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            logger.error("Error fetching league with name {}: {}", name, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/country/{country}")
    public ResponseEntity<List<LeagueDTO>> getLeaguesByCountry(@PathVariable String country) {
        try {
            List<LeagueDTO> leagues = leagueService.getLeaguesByCountry(country);
            return ResponseEntity.ok(leagues);
        } catch (Exception e) {
            logger.error("Error fetching leagues by country {}: {}", country, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/search")
    public ResponseEntity<List<LeagueDTO>> searchLeagues(@RequestParam String query) {
        try {
            List<LeagueDTO> leagues = leagueService.searchLeagues(query);
            return ResponseEntity.ok(leagues);
        } catch (Exception e) {
            logger.error("Error searching leagues with query {}: {}", query, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}/events/count")
    public ResponseEntity<Map<String, Object>> getEventCountByLeague(@PathVariable Long id) {
        try {
            Long eventCount = leagueService.getEventCountByLeague(id);
            return ResponseEntity.ok(Map.of("leagueId", id, "eventCount", eventCount));
        } catch (Exception e) {
            logger.error("Error getting event count for league {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/all")
    public ResponseEntity<Map<String, Object>> getAllLeaguesMap() {
        try {
            Map<String, Object> leaguesMap = new java.util.LinkedHashMap<>();
            List<LeagueDTO> activeLeagues = leagueService.getActiveLeagues();
            if (activeLeagues != null) {
                for (LeagueDTO league : activeLeagues) {
                    if (league == null || league.name() == null || league.name().isBlank()) {
                        continue;
                    }
                    String key = resolveLeagueSlug(league.name());
                    Map<String, Object> entry = new HashMap<>();
                    entry.put("id", league.id());
                    entry.put("name", league.name());
                    entry.put("country", league.country() != null ? league.country() : "");
                    entry.put("color", resolveLeagueColor(key));
                    leaguesMap.put(key, entry);
                }
            }
            return ResponseEntity.ok(leaguesMap);
        } catch (Exception e) {
            logger.error("Error fetching all leagues map: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    private String resolveLeagueSlug(String name) {
        String compact = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (compact.contains("premier")) return "premier";
        if (compact.contains("laliga")) return "laliga";
        if (compact.contains("bundesliga")) return "bundesliga";
        if (compact.contains("seriea")) return "seriea";
        if (compact.contains("ligue1")) return "ligue1";
        if (compact.contains("champions")) return "champions";
        return compact.isEmpty() ? "league" : compact;
    }

    private String resolveLeagueColor(String slug) {
        return switch (slug) {
            case "premier", "seriea" -> "blue";
            case "laliga" -> "red";
            case "bundesliga" -> "green";
            case "ligue1" -> "emerald";
            case "champions" -> "gold";
            default -> "emerald";
        };
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createLeague(@RequestBody LeagueDTO leagueDTO) {
        try {
            LeagueDTO createdLeague = leagueService.createLeague(leagueDTO);
            return ResponseEntity.ok(createdLeague);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error creating league: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to create league"));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> updateLeague(@PathVariable Long id, @RequestBody LeagueDTO leagueDTO) {
        try {
            LeagueDTO updatedLeague = leagueService.updateLeague(id, leagueDTO);
            return ResponseEntity.ok(updatedLeague);
        } catch (ResourceNotFoundException e) {
            logger.warn("League not found with id {}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error updating league with id {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to update league"));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> deleteLeague(@PathVariable Long id) {
        try {
            leagueService.deleteLeague(id);
            return ResponseEntity.noContent().build();
        } catch (ResourceNotFoundException e) {
            logger.warn("League not found with id {}: {}", id, e.getMessage());
            return ResponseEntity.notFound().build();
        } catch (IllegalStateException e) {
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            logger.error("Error deleting league with id {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of("error", "Failed to delete league"));
        }
    }
}