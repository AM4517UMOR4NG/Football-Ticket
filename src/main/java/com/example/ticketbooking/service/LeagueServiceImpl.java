package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.LeagueDTO;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.League;
import com.example.ticketbooking.exception.ResourceNotFoundException;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LeagueServiceImpl implements LeagueService {

    private final LeagueRepository leagueRepository;
    private final WishlistRepository wishlistRepository;
    private final BookingRepository bookingRepository;

    @Override
    @Transactional(readOnly = true)
    public List<LeagueDTO> getAllLeagues() {
        return leagueRepository.findAll().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeagueDTO> getActiveLeagues() {
        return leagueRepository.findActiveLeagues().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public LeagueDTO getLeagueById(Long id) {
        League league = leagueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("League not found with id: " + id));
        return mapToDTO(league);
    }

    @Override
    @Transactional(readOnly = true)
    public LeagueDTO getLeagueByName(String name) {
        League league = leagueRepository.findByName(name)
                .orElseThrow(() -> new ResourceNotFoundException("League not found with name: " + name));
        return mapToDTO(league);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeagueDTO> getLeaguesByCountry(String country) {
        return leagueRepository.findByCountry(country).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeagueDTO> searchLeagues(String searchTerm) {
        return leagueRepository.searchLeagues(searchTerm).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public LeagueDTO createLeague(LeagueDTO leagueDTO) {
        validateLeagueDTO(leagueDTO);
        String trimmedName = leagueDTO.name().trim();
        if (leagueRepository.findByName(trimmedName).isPresent()) {
            throw new IllegalArgumentException("League already exists with name: " + trimmedName);
        }
        League league = mapToEntity(leagueDTO);
        League savedLeague = leagueRepository.save(league);
        return mapToDTO(savedLeague);
    }

    @Override
    @Transactional
    public LeagueDTO updateLeague(Long id, LeagueDTO leagueDTO) {
        validateLeagueDTO(leagueDTO);
        League existingLeague = leagueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("League not found with id: " + id));

        String trimmedName = leagueDTO.name().trim();
        leagueRepository.findByName(trimmedName).ifPresent(other -> {
            if (!other.getId().equals(id)) {
                throw new IllegalArgumentException("League already exists with name: " + trimmedName);
            }
        });

        existingLeague.setName(trimmedName);
        existingLeague.setDescription(leagueDTO.description());
        existingLeague.setCountry(leagueDTO.country().trim());
        existingLeague.setFoundedYear(leagueDTO.foundedYear());
        existingLeague.setLogoUrl(leagueDTO.logoUrl());
        existingLeague.setBannerUrl(leagueDTO.bannerUrl());
        existingLeague.setTotalTeams(leagueDTO.totalTeams());
        existingLeague.setSeasonStart(leagueDTO.seasonStart());
        existingLeague.setSeasonEnd(leagueDTO.seasonEnd());
        if (leagueDTO.status() != null && !leagueDTO.status().isBlank()) {
            existingLeague.setStatus(parseStatus(leagueDTO.status()));
        }
        existingLeague.setUpdatedAt(java.time.LocalDateTime.now());

        League updatedLeague = leagueRepository.save(existingLeague);
        return mapToDTO(updatedLeague);
    }

    @Override
    @Transactional
    public void deleteLeague(Long id) {
        League league = leagueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("League not found with id: " + id));
        if (league.getEvents() != null) {
            for (Event event : league.getEvents()) {
                if (event.getId() != null && bookingRepository.existsByEvent_Id(event.getId())) {
                    throw new IllegalStateException(
                            "Cannot delete league containing matches with existing bookings. Set league status to INACTIVE instead.");
                }
            }
            for (Event event : league.getEvents()) {
                if (event.getId() != null) {
                    wishlistRepository.deleteByEvent_Id(event.getId());
                }
            }
            wishlistRepository.flush();
        }
        leagueRepository.delete(league);
    }

    @Override
    @Transactional(readOnly = true)
    public Long getEventCountByLeague(Long leagueId) {
        return leagueRepository.countEventsByLeagueId(leagueId);
    }

    private void validateLeagueDTO(LeagueDTO leagueDTO) {
        if (leagueDTO == null) {
            throw new IllegalArgumentException("League payload is required");
        }
        if (leagueDTO.name() == null || leagueDTO.name().isBlank()) {
            throw new IllegalArgumentException("League name is required");
        }
        if (leagueDTO.country() == null || leagueDTO.country().isBlank()) {
            throw new IllegalArgumentException("League country is required");
        }
    }

    private League.LeagueStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return League.LeagueStatus.ACTIVE;
        }
        try {
            return League.LeagueStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid league status: " + status);
        }
    }

    private LeagueDTO mapToDTO(League league) {
        return new LeagueDTO(
                league.getId(),
                league.getName(),
                league.getDescription(),
                league.getCountry(),
                league.getFoundedYear(),
                league.getLogoUrl(),
                league.getBannerUrl(),
                league.getTotalTeams(),
                league.getSeasonStart(),
                league.getSeasonEnd(),
                league.getStatus() != null ? league.getStatus().name() : League.LeagueStatus.ACTIVE.name(),
                league.getCreatedAt(),
                league.getUpdatedAt());
    }

    private League mapToEntity(LeagueDTO leagueDTO) {
        League league = new League();
        league.setName(leagueDTO.name().trim());
        league.setDescription(leagueDTO.description());
        league.setCountry(leagueDTO.country().trim());
        league.setFoundedYear(leagueDTO.foundedYear());
        league.setLogoUrl(leagueDTO.logoUrl());
        league.setBannerUrl(leagueDTO.bannerUrl());
        league.setTotalTeams(leagueDTO.totalTeams());
        league.setSeasonStart(leagueDTO.seasonStart());
        league.setSeasonEnd(leagueDTO.seasonEnd());
        league.setStatus(parseStatus(leagueDTO.status()));
        return league;
    }
}