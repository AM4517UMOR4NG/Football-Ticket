package com.example.ticketbooking.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDateTime;

@Entity
@Data
@ToString(exclude = "bookings")
@EqualsAndHashCode(exclude = "bookings")
@Table(name = "users")
@JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = true)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String password;

    private String fullName;
    private String phone;
    private String address;
    private String role;

    @Column(name = "google_id", unique = true)
    private String googleId;

    @Column(name = "token_version")
    private Integer tokenVersion = 0;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private java.util.List<com.example.ticketbooking.entity.Booking> bookings;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    public int getSafeTokenVersion() {
        return tokenVersion != null ? tokenVersion : 0;
    }

    // Default constructor (required by Hibernate)
    public User() {
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}