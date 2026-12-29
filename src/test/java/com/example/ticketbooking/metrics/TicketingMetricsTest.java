package com.example.ticketbooking.metrics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TicketingMetricsTest {

    @Test
    void recordsDomainCountersWithExpectedTags() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        TicketingMetrics metrics = new TicketingMetrics(registry);

        metrics.recordBookingCreated(false);
        metrics.recordBookingCreated(false);
        metrics.recordBookingCreated(true);
        metrics.recordBookingCancelled();
        metrics.recordBookingsExpired(3);
        metrics.recordBookingsExpired(0);
        metrics.recordGateCheckIn(true);
        metrics.recordGateCheckIn(false);
        metrics.recordPaymentWebhook("SETTLEMENT");
        metrics.recordPaymentWebhook(" ");
        metrics.recordCsvExport();

        assertEquals(2.0, registry.get("footballtix.bookings.created").tag("replayed", "false").counter().count());
        assertEquals(1.0, registry.get("footballtix.bookings.created").tag("replayed", "true").counter().count());
        assertEquals(1.0, registry.get("footballtix.bookings.cancelled").counter().count());
        assertEquals(3.0, registry.get("footballtix.bookings.expired").counter().count());
        assertEquals(1.0, registry.get("footballtix.gate.checkins").tag("signature_verified", "true").counter().count());
        assertEquals(1.0, registry.get("footballtix.gate.checkins").tag("signature_verified", "false").counter().count());
        assertEquals(1.0, registry.get("footballtix.payments.webhooks").tag("outcome", "settlement").counter().count());
        assertEquals(1.0, registry.get("footballtix.payments.webhooks").tag("outcome", "unknown").counter().count());
        assertEquals(1.0, registry.get("footballtix.exports.csv").counter().count());
    }
}
