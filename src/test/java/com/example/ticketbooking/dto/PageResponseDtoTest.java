package com.example.ticketbooking.dto;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PageResponseDtoTest {

    @Test
    void preservesPaginationFlagsAndSortMetadata() {
        PageResponseDTO<String> empty = new PageResponseDTO<>(
                List.of(), 0, 10, 0L, 0, false, false, "eventDate", "asc");
        assertTrue(empty.items().isEmpty());
        assertFalse(empty.hasNext());
        assertFalse(empty.hasPrevious());

        PageResponseDTO<String> middle = new PageResponseDTO<>(
                List.of("a", "b"), 1, 2, 6L, 3, true, true, "price", "desc");
        assertEquals(2, middle.items().size());
        assertEquals(1, middle.page());
        assertEquals(3, middle.totalPages());
        assertTrue(middle.hasNext());
        assertTrue(middle.hasPrevious());
        assertEquals("price", middle.sortBy());
        assertEquals("desc", middle.sortDir());
    }
}
