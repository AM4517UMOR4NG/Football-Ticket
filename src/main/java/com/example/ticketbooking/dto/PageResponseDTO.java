package com.example.ticketbooking.dto;

import java.util.List;

/**
 * Standard pagination response envelope for catalog and reporting endpoints.
 */
public record PageResponseDTO<T>(
        List<T> items,
        int page,
        int size,
        long totalItems,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious,
        String sortBy,
        String sortDir
) {}
