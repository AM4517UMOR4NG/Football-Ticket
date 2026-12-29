package com.example.ticketbooking.repository;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BookingRepositoryTest {

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EventRepository eventRepository;

    private User persistUser(String suffix) {
        User u = new User();
        u.setUsername("jpa_bk_user_" + suffix);
        u.setEmail("jpa_bk_" + suffix + "@example.com");
        u.setFullName("JPA Buyer " + suffix);
        u.setRole("USER");
        u.setPassword("$2a$10$dummy");
        return userRepository.saveAndFlush(u);
    }

    private Event persistEvent(String suffix) {
        Event e = new Event();
        e.setTitle("JPA Match " + suffix);
        e.setVenue("JPA Arena");
        e.setEventDate(LocalDateTime.now().plusDays(12));
        e.setTotalSeats(1000);
        e.setAvailableSeats(990);
        e.setPrice(new BigDecimal("200000.00"));
        e.setStatus(Event.EventStatus.ACTIVE);
        return eventRepository.saveAndFlush(e);
    }

    @Test
    void queriesLocksIdempotencyLookupAndStalePendingCutoffWork() {
        User buyer = persistUser("01");
        Event event = persistEvent("01");

        Booking stale = new Booking();
        stale.setBookingReference("BK-JPA-STALE-01");
        stale.setUser(buyer);
        stale.setEvent(event);
        stale.setNumberOfTickets(2);
        stale.setTotalAmount(new BigDecimal("400000.00"));
        stale.setStatus(Booking.BookingStatus.PENDING);
        stale.setBookingDate(LocalDateTime.now().minusHours(2));
        stale.setIdempotencyKey("jpa-idem-key-0001");
        stale = bookingRepository.saveAndFlush(stale);

        Booking confirmed = new Booking();
        confirmed.setBookingReference("BK-JPA-CONF-01");
        confirmed.setUser(buyer);
        confirmed.setEvent(event);
        confirmed.setNumberOfTickets(1);
        confirmed.setTotalAmount(new BigDecimal("200000.00"));
        confirmed.setStatus(Booking.BookingStatus.CONFIRMED);
        confirmed.setBookingDate(LocalDateTime.now());
        confirmed = bookingRepository.saveAndFlush(confirmed);

        assertThat(bookingRepository.findByUser(buyer)).hasSize(2);
        assertThat(bookingRepository.findByUser_Id(buyer.getId())).hasSize(2);
        assertThat(bookingRepository.findByEvent_Id(event.getId())).hasSize(2);
        assertThat(bookingRepository.findByBookingReference("BK-JPA-STALE-01")).isPresent();
        assertThat(bookingRepository.findByIdForUpdate(stale.getId())).isPresent();
        assertThat(bookingRepository.findByBookingReferenceForUpdate("BK-JPA-CONF-01")).isPresent();
        assertThat(bookingRepository.findByUser_IdAndIdempotencyKey(buyer.getId(), "jpa-idem-key-0001"))
                .isPresent().get().extracting(Booking::getId).isEqualTo(stale.getId());
        assertThat(bookingRepository.countByUser_IdAndStatus(buyer.getId(), Booking.BookingStatus.PENDING))
                .isEqualTo(1L);
        assertThat(bookingRepository.findByStatusAndBookingDateBefore(
                Booking.BookingStatus.PENDING, LocalDateTime.now().minusMinutes(30)))
                .extracting(Booking::getBookingReference)
                .contains("BK-JPA-STALE-01")
                .doesNotContain("BK-JPA-CONF-01");
    }

    @Test
    void enforcesUniqueConstraintOnUserAndIdempotencyKey() {
        User buyer = persistUser("02");
        Event event = persistEvent("02");

        Booking first = new Booking();
        first.setBookingReference("BK-JPA-UNIQ-1");
        first.setUser(buyer);
        first.setEvent(event);
        first.setNumberOfTickets(1);
        first.setTotalAmount(new BigDecimal("200000.00"));
        first.setStatus(Booking.BookingStatus.PENDING);
        first.setIdempotencyKey("jpa-dup-key-9999");
        bookingRepository.saveAndFlush(first);

        Booking duplicate = new Booking();
        duplicate.setBookingReference("BK-JPA-UNIQ-2");
        duplicate.setUser(buyer);
        duplicate.setEvent(event);
        duplicate.setNumberOfTickets(1);
        duplicate.setTotalAmount(new BigDecimal("200000.00"));
        duplicate.setStatus(Booking.BookingStatus.PENDING);
        duplicate.setIdempotencyKey("jpa-dup-key-9999");

        assertThrows(DataIntegrityViolationException.class, () -> bookingRepository.saveAndFlush(duplicate));
    }
}
