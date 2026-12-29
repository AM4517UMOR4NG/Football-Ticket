package com.example.ticketbooking.controller;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.security.SecurityAuditService;
import com.example.ticketbooking.service.MidtransService;
import com.example.ticketbooking.service.UserService;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    private static final String SERVER_KEY = "SB-Mid-server-unit-test-key";

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private EventRepository eventRepository;

    @Mock
    private MidtransService midtransService;

    @Mock
    private UserService userService;

    @Mock
    private SecurityAuditService securityAuditService;

    @InjectMocks
    private PaymentController controller;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "serverKey", SERVER_KEY);
        ReflectionTestUtils.setField(controller, "allowSimulation", false);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private String sha512(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-512");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    @Test
    void getClientKeyReturnsMidtransConfigMetadata() {
        when(midtransService.getClientKey()).thenReturn("SB-Mid-client-123");
        when(midtransService.isConfigured()).thenReturn(true);
        when(midtransService.isProduction()).thenReturn(false);

        ResponseEntity<?> res = controller.getClientKey();
        assertEquals(200, res.getStatusCode().value());
        Map<?, ?> body = assertInstanceOf(Map.class, res.getBody());
        assertEquals("SB-Mid-client-123", body.get("clientKey"));
        assertEquals(true, body.get("configured"));
    }

    @Test
    void handleNotificationVerifiesSignatureAmountAndAppliesSettlementOrExpire() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("127.0.0.1");

        // Unconfigured gateway returns 503
        ReflectionTestUtils.setField(controller, "serverKey", "");
        assertEquals(503, controller.handleNotification(Map.of(), req).getStatusCode().value());

        ReflectionTestUtils.setField(controller, "serverKey", SERVER_KEY);
        // Invalid signature returns 403
        Map<String, Object> badSigPayload = Map.of(
                "order_id", "BK-1",
                "status_code", "200",
                "gross_amount", "250000.00",
                "signature_key", "deadbeef",
                "transaction_status", "settlement");
        assertEquals(403, controller.handleNotification(badSigPayload, req).getStatusCode().value());
        verify(securityAuditService).logSuspiciousActivity(eq("MIDTRANS_INVALID_SIGNATURE"), eq("127.0.0.1"), any());

        Event event = new Event();
        event.setId(10L);
        event.setTotalSeats(100);
        event.setAvailableSeats(98);

        Booking booking = new Booking();
        booking.setBookingReference("BK-1");
        booking.setTotalAmount(new BigDecimal("250000.00"));
        booking.setNumberOfTickets(2);
        booking.setEvent(event);
        booking.setStatus(Booking.BookingStatus.PENDING);

        // Amount mismatch returns 400
        String mismatchSig = sha512("BK-1" + "200" + "100.00" + SERVER_KEY);
        when(bookingRepository.findByBookingReferenceForUpdate("BK-1")).thenReturn(Optional.of(booking));
        Map<String, Object> mismatchPayload = Map.of(
                "order_id", "BK-1",
                "status_code", "200",
                "gross_amount", "100.00",
                "signature_key", mismatchSig,
                "transaction_status", "settlement");
        assertEquals(400, controller.handleNotification(mismatchPayload, req).getStatusCode().value());

        // Valid settlement confirms booking
        String validSig = sha512("BK-1" + "200" + "250000.00" + SERVER_KEY);
        Map<String, Object> okPayload = Map.of(
                "order_id", "BK-1",
                "status_code", "200",
                "gross_amount", "250000.00",
                "signature_key", validSig,
                "transaction_status", "settlement",
                "payment_type", "qris");
        assertEquals(200, controller.handleNotification(okPayload, req).getStatusCode().value());
        assertEquals(Booking.BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("qris", booking.getPaymentType());

        // Expire cancels and restores seats
        booking.setStatus(Booking.BookingStatus.PENDING);
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        Map<String, Object> expirePayload = Map.of(
                "order_id", "BK-1",
                "status_code", "200",
                "gross_amount", "250000.00",
                "signature_key", validSig,
                "transaction_status", "expire");
        assertEquals(200, controller.handleNotification(expirePayload, req).getStatusCode().value());
        assertEquals(Booking.BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(100, event.getAvailableSeats());

        // Late settlement arriving after booking is already CANCELLED must stay CANCELLED and raise an audit alert
        assertEquals(200, controller.handleNotification(okPayload, req).getStatusCode().value());
        assertEquals(Booking.BookingStatus.CANCELLED, booking.getStatus());
        verify(securityAuditService).logSuspiciousActivity(
                eq("LATE_PAYMENT_ON_CANCELLED_BOOKING"), eq("midtrans"), contains("BK-1"));
    }

    @Test
    void statusAndSyncEndpointsEnforceOwnershipAndGatewayMode() throws Exception {
        User owner = new User();
        owner.setId(1L);
        owner.setUsername("fan1");
        owner.setRole("USER");

        User other = new User();
        other.setId(2L);

        Booking booking = new Booking();
        booking.setBookingReference("BK-SYNC");
        booking.setUser(other);
        booking.setStatus(Booking.BookingStatus.PENDING);

        assertEquals(401, controller.getPaymentStatus("BK-SYNC").getStatusCode().value());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("fan1", null, List.of()));
        when(userService.findByUsername("fan1")).thenReturn(Optional.of(owner));
        when(bookingRepository.findByBookingReference("BK-SYNC")).thenReturn(Optional.of(booking));
        assertEquals(403, controller.getPaymentStatus("BK-SYNC").getStatusCode().value());

        booking.setUser(owner);
        assertEquals(200, controller.getPaymentStatus("BK-SYNC").getStatusCode().value());

        when(bookingRepository.findByBookingReferenceForUpdate("BK-SYNC")).thenReturn(Optional.of(booking));
        when(midtransService.isConfigured()).thenReturn(false);
        assertEquals(503, controller.syncStatus("BK-SYNC").getStatusCode().value());

        when(midtransService.isConfigured()).thenReturn(true);
        when(midtransService.checkTransactionStatus("BK-SYNC"))
                .thenReturn(new JSONObject(Map.of("transaction_status", "settlement", "payment_type", "bank_transfer")));
        ResponseEntity<?> synced = controller.syncStatus("BK-SYNC");
        assertEquals(200, synced.getStatusCode().value());
        assertEquals(Booking.BookingStatus.CONFIRMED, booking.getStatus());
    }
}
