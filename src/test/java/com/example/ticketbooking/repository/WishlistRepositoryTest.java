package com.example.ticketbooking.repository;

import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.entity.Wishlist;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class WishlistRepositoryTest {

    @Autowired
    private WishlistRepository wishlistRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    @Test
    void wishlistOrderingNotificationFiltersAndDeletionQueriesWork() {
        User user = new User();
        user.setUsername("jpa_wl_user_01");
        user.setEmail("jpa_wl_01@example.com");
        user.setFullName("Wishlist Tester");
        user.setRole("USER");
        user.setPassword("$2a$10$dummy");
        user = userRepository.saveAndFlush(user);

        Event e1 = new Event();
        e1.setTitle("JPA WL Match 1");
        e1.setVenue("Venue 1");
        e1.setEventDate(LocalDateTime.now().plusDays(8));
        e1.setTotalSeats(100);
        e1.setAvailableSeats(100);
        e1.setPrice(new BigDecimal("100000.00"));
        e1 = eventRepository.saveAndFlush(e1);

        Event e2 = new Event();
        e2.setTitle("JPA WL Match 2");
        e2.setVenue("Venue 2");
        e2.setEventDate(LocalDateTime.now().plusDays(16));
        e2.setTotalSeats(100);
        e2.setAvailableSeats(100);
        e2.setPrice(new BigDecimal("150000.00"));
        e2 = eventRepository.saveAndFlush(e2);

        Wishlist w1 = new Wishlist();
        w1.setUser(user);
        w1.setEvent(e1);
        w1.setAddedDate(LocalDateTime.now().minusHours(2));
        w1.setNotifyOnPriceDrop(true);
        w1.setNotifyBeforeEvent(false);
        wishlistRepository.saveAndFlush(w1);

        Wishlist w2 = new Wishlist();
        w2.setUser(user);
        w2.setEvent(e2);
        w2.setAddedDate(LocalDateTime.now());
        w2.setNotifyOnPriceDrop(false);
        w2.setNotifyBeforeEvent(true);
        wishlistRepository.saveAndFlush(w2);

        assertThat(wishlistRepository.findByUserOrderByAddedDateDesc(user))
                .extracting(w -> w.getEvent().getId())
                .containsExactly(e2.getId(), e1.getId());
        assertThat(wishlistRepository.findByUserIdOrderByAddedDateDesc(user.getId())).hasSize(2);
        assertThat(wishlistRepository.existsByUserAndEvent(user, e1)).isTrue();
        assertThat(wishlistRepository.existsByUserIdAndEventId(user.getId(), e2.getId())).isTrue();
        assertThat(wishlistRepository.findByUserIdAndEventId(user.getId(), e1.getId())).isPresent();
        assertThat(wishlistRepository.countByEventId(e1.getId())).isEqualTo(1L);
        assertThat(wishlistRepository.findWishlistsWithPriceDropNotification(user.getId())).hasSize(1);
        assertThat(wishlistRepository.findWishlistsWithEventNotification(user.getId())).hasSize(1);

        wishlistRepository.deleteByUserAndEvent(user, e1);
        wishlistRepository.flush();
        assertThat(wishlistRepository.existsByUserIdAndEventId(user.getId(), e1.getId())).isFalse();

        wishlistRepository.deleteByUser_Id(user.getId());
        wishlistRepository.flush();
        assertThat(wishlistRepository.findByUserIdOrderByAddedDateDesc(user.getId())).isEmpty();
    }
}
