package com.example.ticketbooking.service;

import com.example.ticketbooking.dto.WishlistDTO;
import com.example.ticketbooking.dto.WishlistRequestDTO;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.entity.Wishlist;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.repository.WishlistRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WishlistServiceTest {

    @Mock
    private WishlistRepository wishlistRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EventRepository eventRepository;

    private WishlistService wishlistService;
    private User user;
    private Event event;

    @BeforeEach
    void setUp() {
        wishlistService = new WishlistService(wishlistRepository, userRepository, eventRepository);
        user = new User();
        user.setId(5L);
        user.setUsername("fan5");

        event = new Event();
        event.setId(12L);
        event.setTitle("Arsenal vs Liverpool");
        event.setVenue("Emirates Stadium");
        event.setEventDate(LocalDateTime.now().plusDays(14));
    }

    @Test
    void addsUpdatesChecksAndRemovesWishlistItem() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(eventRepository.findById(12L)).thenReturn(Optional.of(event));
        when(wishlistRepository.existsByUserAndEvent(user, event)).thenReturn(false);
        when(wishlistRepository.save(any(Wishlist.class))).thenAnswer(inv -> {
            Wishlist w = inv.getArgument(0);
            w.setId(77L);
            return w;
        });

        WishlistDTO added = wishlistService.addToWishlist(5L, new WishlistRequestDTO(12L, true, false));
        assertThat(added.id()).isEqualTo(77L);
        assertThat(added.eventTitle()).isEqualTo("Arsenal vs Liverpool");
        assertThat(added.notifyOnPriceDrop()).isTrue();
        assertThat(added.notifyBeforeEvent()).isFalse();

        Wishlist stored = new Wishlist();
        stored.setId(77L);
        stored.setUser(user);
        stored.setEvent(event);
        stored.setNotifyOnPriceDrop(true);
        stored.setNotifyBeforeEvent(false);

        when(wishlistRepository.findByUserIdAndEventId(5L, 12L)).thenReturn(Optional.of(stored));
        WishlistDTO updated = wishlistService.updateWishlistSettings(5L, 12L, new WishlistRequestDTO(12L, false, true));
        assertThat(updated.notifyOnPriceDrop()).isFalse();
        assertThat(updated.notifyBeforeEvent()).isTrue();

        when(wishlistRepository.existsByUserIdAndEventId(5L, 12L)).thenReturn(true);
        when(wishlistRepository.findByUserIdOrderByAddedDateDesc(5L)).thenReturn(List.of(stored));
        assertThat(wishlistService.isEventInWishlist(5L, 12L)).isTrue();
        assertThat(wishlistService.getWishlistCount(5L)).isEqualTo(1L);

        when(wishlistRepository.existsByUserAndEvent(user, event)).thenReturn(true);
        wishlistService.removeFromWishlist(5L, 12L);
        verify(wishlistRepository).deleteByUserAndEvent(user, event);
    }

    @Test
    void rejectsDuplicateWishlistAdditionAndMissingRemoval() {
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(eventRepository.findById(12L)).thenReturn(Optional.of(event));
        when(wishlistRepository.existsByUserAndEvent(user, event)).thenReturn(true);

        assertThatThrownBy(() -> wishlistService.addToWishlist(5L, new WishlistRequestDTO(12L, false, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("already in your wishlist");

        when(wishlistRepository.existsByUserAndEvent(user, event)).thenReturn(false);
        assertThatThrownBy(() -> wishlistService.removeFromWishlist(5L, 12L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not in your wishlist");
    }
}
