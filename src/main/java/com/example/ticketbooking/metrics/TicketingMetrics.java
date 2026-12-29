package com.example.ticketbooking.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Domain-specific Micrometer counters exposed via /actuator/prometheus (ADMIN-only).
 */
@Component
public class TicketingMetrics {

    private final MeterRegistry meterRegistry;
    private final Counter bookingsCreatedFresh;
    private final Counter bookingsCreatedReplayed;
    private final Counter bookingsCancelled;
    private final Counter bookingsExpired;
    private final Counter gateCheckInsVerified;
    private final Counter gateCheckInsManual;
    private final Counter csvExports;

    public TicketingMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;

        this.bookingsCreatedFresh = Counter.builder("footballtix.bookings.created")
                .description("Total ticket bookings created or replayed via idempotency")
                .tag("replayed", "false")
                .register(meterRegistry);

        this.bookingsCreatedReplayed = Counter.builder("footballtix.bookings.created")
                .description("Total ticket bookings created or replayed via idempotency")
                .tag("replayed", "true")
                .register(meterRegistry);

        this.bookingsCancelled = Counter.builder("footballtix.bookings.cancelled")
                .description("Total ticket bookings cancelled by user or staff")
                .register(meterRegistry);

        this.bookingsExpired = Counter.builder("footballtix.bookings.expired")
                .description("Total stale unpaid PENDING bookings automatically expired")
                .register(meterRegistry);

        this.gateCheckInsVerified = Counter.builder("footballtix.gate.checkins")
                .description("Total stadium gate ticket check-ins completed")
                .tag("signature_verified", "true")
                .register(meterRegistry);

        this.gateCheckInsManual = Counter.builder("footballtix.gate.checkins")
                .description("Total stadium gate ticket check-ins completed")
                .tag("signature_verified", "false")
                .register(meterRegistry);

        this.csvExports = Counter.builder("footballtix.exports.csv")
                .description("Total sanitized CSV booking exports generated")
                .register(meterRegistry);
    }

    public void recordBookingCreated(boolean replayed) {
        if (replayed) {
            bookingsCreatedReplayed.increment();
        } else {
            bookingsCreatedFresh.increment();
        }
    }

    public void recordBookingCancelled() {
        bookingsCancelled.increment();
    }

    public void recordBookingsExpired(int count) {
        if (count > 0) {
            bookingsExpired.increment(count);
        }
    }

    public void recordGateCheckIn(boolean signatureVerified) {
        if (signatureVerified) {
            gateCheckInsVerified.increment();
        } else {
            gateCheckInsManual.increment();
        }
    }

    public void recordPaymentWebhook(String outcome) {
        String normalized = (outcome == null || outcome.isBlank()) ? "unknown" : outcome.trim().toLowerCase();
        Counter.builder("footballtix.payments.webhooks")
                .description("Total Midtrans payment webhook notifications processed")
                .tag("outcome", normalized)
                .register(meterRegistry)
                .increment();
    }

    public void recordCsvExport() {
        csvExports.increment();
    }
}
