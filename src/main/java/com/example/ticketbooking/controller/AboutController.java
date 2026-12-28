package com.example.ticketbooking.controller;

import com.example.ticketbooking.service.EventService;
import com.example.ticketbooking.service.LeagueService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/about")
@RequiredArgsConstructor
public class AboutController {

    private static final Logger logger = LoggerFactory.getLogger(AboutController.class);

    private final EventService eventService;
    private final LeagueService leagueService;

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getCompanyStats() {
        try {
            Map<String, Object> stats = new HashMap<>();
            stats.put("totalEvents", eventService.getAllEvents().size());
            stats.put("totalLeagues", leagueService.getAllLeagues().size());
            stats.put("activeLeagues", leagueService.getActiveLeagues().size());

            stats.put("companyInfo", Map.of(
                    "name", "FootballTix",
                    "founded", "2024",
                    "headquarters", "Jakarta, Indonesia",
                    "mission", "Deliver fast, transparent, and tamper-resistant ticketing for football supporters.",
                    "vision", "Make every matchday check-in seamless from online checkout to stadium gate."));

            stats.put("contactInfo", Map.of(
                    "email", "support@footballtix.com",
                    "phone", "+62 21 5550 1928",
                    "address", "Jl. Jenderal Sudirman Kav. 52, Jakarta",
                    "website", "footballtix.com"));

            stats.put("socialMedia", Map.of(
                    "github", "github.com/AM4517UMOR4NG/Football-Ticket",
                    "twitter", "twitter.com/footballtix",
                    "instagram", "instagram.com/footballtix",
                    "linkedin", "linkedin.com/company/footballtix"));

            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            logger.error("Error fetching company stats: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/team")
    public ResponseEntity<Map<String, Object>> getTeamInfo() {
        try {
            List<Map<String, Object>> team = List.of(
                    Map.of(
                            "name", "Alogo Situmorang",
                            "position", "Founder & Lead Backend Engineer",
                            "bio", "Architects the Spring Boot ticketing engine, concurrency controls, and payment verification pipeline.",
                            "image", ""),
                    Map.of(
                            "name", "Daniel Pratama",
                            "position", "Platform & Security Engineer",
                            "bio", "Focuses on JWT session hardening, HMAC QR validation, and container security.",
                            "image", ""),
                    Map.of(
                            "name", "Nadia Kusuma",
                            "position", "Head of Matchday Operations",
                            "bio", "Leads stadium gate onboarding, box-office workflows, and league partner coordination.",
                            "image", ""),
                    Map.of(
                            "name", "Rafi Santoso",
                            "position", "Frontend & Product Designer",
                            "bio", "Designs fast, accessible match catalogs and real-time cashier check-in interfaces.",
                            "image", ""));

            return ResponseEntity.ok(Map.of(
                    "team", team,
                    "totalMembers", team.size()));
        } catch (Exception e) {
            logger.error("Error fetching team info: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/values")
    public ResponseEntity<Map<String, Object>> getCompanyValues() {
        try {
            List<Map<String, Object>> companyValues = List.of(
                    Map.of(
                            "title", "Supporter First",
                            "description", "Clear pricing, instant digital passes, and reliable checkout on high-demand matchdays.",
                            "icon", "heart"),
                    Map.of(
                            "title", "Engineering Rigor",
                            "description", "Row-level seat locking and verified webhooks prevent overselling and payment tampering.",
                            "icon", "lightbulb"),
                    Map.of(
                            "title", "Security by Default",
                            "description", "Role-isolated APIs, signed QR passes, and zero hardcoded production secrets.",
                            "icon", "shield"),
                    Map.of(
                            "title", "Operational Speed",
                            "description", "Sub-second gate QR validation keeps stadium turnstiles moving before kick-off.",
                            "icon", "star"));

            return ResponseEntity.ok(Map.of("values", companyValues));
        } catch (Exception e) {
            logger.error("Error fetching company values: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }
}