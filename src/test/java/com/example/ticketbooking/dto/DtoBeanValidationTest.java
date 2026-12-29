package com.example.ticketbooking.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DtoBeanValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void bookingRequestValidatesEventIdAndTicketBounds() {
        BookingRequestDTO valid = new BookingRequestDTO();
        valid.setEventId(1L);
        valid.setNumberOfTickets(3);
        assertTrue(validator.validate(valid).isEmpty());

        BookingRequestDTO tooMany = new BookingRequestDTO();
        tooMany.setEventId(null);
        tooMany.setNumberOfTickets(11);
        Set<ConstraintViolation<BookingRequestDTO>> violations = validator.validate(tooMany);
        assertEquals(2, violations.size());
    }

    @Test
    void userRegistrationValidatesUsernameEmailPasswordAndFullName() {
        UserRegistrationDTO valid = new UserRegistrationDTO(
                "supporter1", "fan@example.com", "StrongPass!1", "Fan Name", "0812345678", "USER");
        assertTrue(validator.validate(valid).isEmpty());

        UserRegistrationDTO invalid = new UserRegistrationDTO(
                "ab", "not-an-email", "short", "", "1234567890123456", "USER");
        assertTrue(validator.validate(invalid).size() >= 4);
    }

    @Test
    void loginRequestAndWishlistRequestEnforceRequiredFields() {
        assertTrue(validator.validate(new LoginRequest("user1", "pass1234")).isEmpty());
        assertEquals(2, validator.validate(new LoginRequest("", "")).size());

        assertTrue(validator.validate(new WishlistRequestDTO(10L, true, true)).isEmpty());
        assertEquals(1, validator.validate(new WishlistRequestDTO(null, true, false)).size());
    }
}
