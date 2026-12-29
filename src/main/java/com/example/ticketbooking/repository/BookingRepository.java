package com.example.ticketbooking.repository;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {
    List<Booking> findByUser(User user);

    List<Booking> findByUser_Id(Long userId);

    List<Booking> findByEvent_Id(Long eventId);

    boolean existsByEvent_Id(Long eventId);

    Optional<Booking> findByBookingReference(String bookingReference);

    Optional<Booking> findByUser_IdAndIdempotencyKey(Long userId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.bookingReference = :bookingReference")
    Optional<Booking> findByBookingReferenceForUpdate(@Param("bookingReference") String bookingReference);

    List<Booking> findByStatus(Booking.BookingStatus status);

    long countByStatus(Booking.BookingStatus status);

    long countByUser_IdAndStatus(Long userId, Booking.BookingStatus status);

    List<Booking> findByStatusAndBookingDateBefore(Booking.BookingStatus status, LocalDateTime cutoff);
}