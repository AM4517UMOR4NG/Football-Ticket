package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.security.JwtTokenProvider;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class QrCodeServiceTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private QrCodeService qrCodeService;

    @BeforeEach
    void setUp() {
        lenient().when(jwtTokenProvider.deriveDomainKey(anyString()))
                .thenReturn("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
        qrCodeService = new QrCodeService(jwtTokenProvider);
    }

    @Test
    void signsVerifiesExtractsRefAndEncodesScannablePng() throws Exception {
        Event event = new Event();
        event.setId(42L);

        Booking booking = new Booking();
        booking.setBookingReference("BK-2026-XYZ");
        booking.setEvent(event);
        booking.setNumberOfTickets(3);
        booking.setStatus(Booking.BookingStatus.CONFIRMED);

        String payload = qrCodeService.buildTicketPayload(booking);
        assertThat(payload).startsWith("FOOTBALLTIX|REF:BK-2026-XYZ|EVENT:42|QTY:3|STATUS:CONFIRMED|SIG:");
        assertThat(qrCodeService.verifyTicketPayload(payload)).isTrue();
        assertThat(qrCodeService.extractBookingReference(payload)).isEqualTo("BK-2026-XYZ");

        byte[] png = qrCodeService.generateQrCodePng(payload, 220);
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(img).isNotNull();
        assertThat(img.getWidth()).isEqualTo(220);

        Result decoded = new MultiFormatReader()
                .decode(
                        new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img))),
                        Map.of(DecodeHintType.PURE_BARCODE, Boolean.TRUE));
        assertThat(decoded.getText()).isEqualTo(payload);
    }

    @Test
    void rejectsTamperedOrMalformedPayloads() {
        Event event = new Event();
        event.setId(7L);
        Booking booking = new Booking();
        booking.setBookingReference("BK-999");
        booking.setEvent(event);
        booking.setNumberOfTickets(1);
        booking.setStatus(Booking.BookingStatus.CONFIRMED);

        String payload = qrCodeService.buildTicketPayload(booking);
        assertThat(qrCodeService.verifyTicketPayload(payload.replace("QTY:1", "QTY:5"))).isFalse();
        assertThat(qrCodeService.verifyTicketPayload("FOOTBALLTIX|REF:BK-999")).isFalse();
        assertThat(qrCodeService.verifyTicketPayload(null)).isFalse();
        assertThat(qrCodeService.extractBookingReference("")).isNull();
        assertThat(qrCodeService.extractBookingReference("NO_REF_FIELD")).isNull();
    }
}
