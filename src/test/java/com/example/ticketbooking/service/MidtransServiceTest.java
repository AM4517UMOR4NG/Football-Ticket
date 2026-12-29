package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MidtransServiceTest {

    @Test
    void remainsUnconfiguredAndFailsClosedWhenKeysAreBlank() {
        MidtransService service = new MidtransService();
        ReflectionTestUtils.setField(service, "serverKey", "");
        ReflectionTestUtils.setField(service, "clientKey", "");
        ReflectionTestUtils.setField(service, "isProduction", false);
        service.init();

        assertThat(service.isConfigured()).isFalse();
        assertThat(service.isProduction()).isFalse();
        assertThat(service.getClientKey()).isEmpty();

        assertThatThrownBy(() -> service.checkTransactionStatus("BK-1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");

        assertThatThrownBy(() -> service.createSnapTransaction(new Booking()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not configured");
    }

    @Test
    void initializesSandboxClientsWhenKeysAreProvided() {
        MidtransService service = new MidtransService();
        ReflectionTestUtils.setField(service, "serverKey", "SB-Mid-server-test-key");
        ReflectionTestUtils.setField(service, "clientKey", "SB-Mid-client-test-key");
        ReflectionTestUtils.setField(service, "isProduction", false);
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://tickets.example.com/");
        service.init();

        assertThat(service.isConfigured()).isTrue();
        assertThat(service.isProduction()).isFalse();
        assertThat(service.getClientKey()).isEqualTo("SB-Mid-client-test-key");
    }
}
