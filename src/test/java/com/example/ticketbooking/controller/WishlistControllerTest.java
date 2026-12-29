package com.example.ticketbooking.controller;

import com.example.ticketbooking.dto.WishlistDTO;
import com.example.ticketbooking.dto.WishlistRequestDTO;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.service.UserService;
import com.example.ticketbooking.service.WishlistService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WishlistControllerTest {

    @Mock
    private WishlistService wishlistService;

    @Mock
    private UserService userService;

    @InjectMocks
    private WishlistController controller;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authFan() {
        User fan = new User();
        fan.setId(8L);
        fan.setUsername("fan8");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("fan8", null, List.of()));
        when(userService.findByUsername("fan8")).thenReturn(Optional.of(fan));
    }

    @Test
    void returns401WhenUnauthenticated() {
        WishlistRequestDTO req = new WishlistRequestDTO(10L, true, true);
        assertEquals(401, controller.addToWishlist(req).getStatusCode().value());
        assertEquals(401, controller.removeFromWishlist(10L).getStatusCode().value());
        assertEquals(401, controller.getMyWishlist().getStatusCode().value());
        assertEquals(401, controller.checkEventInWishlist(10L).getStatusCode().value());
        assertEquals(401, controller.updateWishlistSettings(10L, req).getStatusCode().value());
        assertEquals(401, controller.getWishlistCount().getStatusCode().value());
    }

    @Test
    void authenticatedWishlistOperationsDelegateToService() {
        authFan();
        WishlistRequestDTO req = new WishlistRequestDTO(10L, true, false);
        WishlistDTO dto = new WishlistDTO(1L, 8L, "fan8", 10L, "Derby", "Stadium",
                LocalDateTime.now().plusDays(5), null, LocalDateTime.now(), true, false);

        when(wishlistService.addToWishlist(8L, req)).thenReturn(dto);
        when(wishlistService.getUserWishlist(8L)).thenReturn(List.of(dto));
        when(wishlistService.isEventInWishlist(8L, 10L)).thenReturn(true);
        when(wishlistService.updateWishlistSettings(8L, 10L, req)).thenReturn(dto);
        when(wishlistService.getWishlistCount(8L)).thenReturn(1L);
        when(wishlistService.getEventWishlistCount(10L)).thenReturn(5L);

        assertEquals(200, controller.addToWishlist(req).getStatusCode().value());
        assertEquals(200, controller.removeFromWishlist(10L).getStatusCode().value());
        assertEquals(200, controller.getMyWishlist().getStatusCode().value());
        assertEquals(true, ((Map<?, ?>) controller.checkEventInWishlist(10L).getBody()).get("isInWishlist"));
        assertEquals(200, controller.updateWishlistSettings(10L, req).getStatusCode().value());
        assertEquals(1L, ((Map<?, ?>) controller.getWishlistCount().getBody()).get("count"));

        ResponseEntity<?> eventCount = controller.getEventWishlistCount(10L);
        assertEquals(200, eventCount.getStatusCode().value());
        assertEquals(5L, ((Map<?, ?>) eventCount.getBody()).get("count"));
    }
}
