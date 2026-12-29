package com.example.ticketbooking.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FAQControllerTest {

    @Test
    void getFaqPageForwardsToStaticFaqHtml() {
        FAQController controller = new FAQController();
        assertEquals("forward:/faq.html", controller.getFAQPage());
    }
}
