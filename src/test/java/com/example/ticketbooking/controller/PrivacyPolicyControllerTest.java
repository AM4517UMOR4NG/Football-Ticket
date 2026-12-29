package com.example.ticketbooking.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;

class PrivacyPolicyControllerTest {

    @Test
    void privacyPolicyRoutesReturnForwardAndOkResponses() {
        PrivacyPolicyController controller = new PrivacyPolicyController();

        assertEquals("forward:/privacy-policy.html", controller.showPrivacyPolicyPage());

        ResponseEntity<String> consent = controller.updateCookieConsent();
        assertEquals(200, consent.getStatusCode().value());
        assertTrue(consent.getBody().contains("Cookie consent"));

        ResponseEntity<String> download = controller.downloadPrivacyPolicy();
        assertEquals(200, download.getStatusCode().value());
        assertTrue(download.getBody().contains("Privacy Policy"));
    }
}
