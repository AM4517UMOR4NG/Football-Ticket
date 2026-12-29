package com.example.ticketbooking.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TermsControllerTest {

    @Test
    void getTermsPageForwardsToStaticTermsHtml() {
        TermsController controller = new TermsController();
        assertEquals("forward:/terms.html", controller.getTermsPage());
    }
}
