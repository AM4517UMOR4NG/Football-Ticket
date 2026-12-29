package com.example.ticketbooking.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HomeControllerTest {

    @Test
    void homeForwardsToStaticLandingHtml() {
        HomeController controller = new HomeController();
        assertEquals("forward:/landing.html", controller.home());
    }
}
