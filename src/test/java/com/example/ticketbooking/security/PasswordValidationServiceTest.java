package com.example.ticketbooking.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordValidationServiceTest {

    private PasswordValidationService service;

    @BeforeEach
    void setUp() {
        service = new PasswordValidationService();
    }

    @Test
    void acceptsStrongPasswordMeetingAllRules() {
        PasswordValidationService.PasswordValidationResult result = service.validatePassword("Str0ng#K!ck94");
        assertThat(result.isValid()).isTrue();
        assertThat(result.getErrors()).isEmpty();
        assertThat(result.getErrorMessage()).isEmpty();
    }

    @Test
    void rejectsNullOrBlankPassword() {
        assertThat(service.validatePassword(null).isValid()).isFalse();
        assertThat(service.validatePassword("   ").getErrorMessage()).contains("empty");
    }

    @Test
    void rejectsTooShortOrTooLongPassword() {
        assertThat(service.validatePassword("A1!b").isValid()).isFalse();
        String overMax = "A1!" + "x".repeat(130);
        PasswordValidationService.PasswordValidationResult tooLong = service.validatePassword(overMax);
        assertThat(tooLong.isValid()).isFalse();
        assertThat(tooLong.getErrorMessage()).contains("128");
    }

    @Test
    void rejectsMissingCharacterClasses() {
        assertThat(service.validatePassword("lowercase#94").getErrorMessage()).contains("uppercase");
        assertThat(service.validatePassword("UPPERCASE#94").getErrorMessage()).contains("lowercase");
        assertThat(service.validatePassword("NoDigits#Here").getErrorMessage()).contains("number");
        assertThat(service.validatePassword("NoSpecial94Char").getErrorMessage()).contains("special");
    }

    @Test
    void rejectsCommonSequentialAndRepeatedPatterns() {
        assertThat(service.validatePassword("Admin#94X!").getErrorMessage()).contains("common");
        assertThat(service.validatePassword("Xyz#123M9!").getErrorMessage()).contains("sequential");
        assertThat(service.validatePassword("Kaaap#94M!").getErrorMessage()).contains("repeated");
    }
}
