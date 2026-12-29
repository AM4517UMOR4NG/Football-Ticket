package com.example.ticketbooking.service;

import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.security.JwtTokenProvider;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

@Service
public class QrCodeService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String SIG_SEPARATOR = "|SIG:";
    private static final String QR_KEY_DOMAIN = "footballtix-qr-ticket-pass-v1";

    private final JwtTokenProvider jwtTokenProvider;

    public QrCodeService(JwtTokenProvider jwtTokenProvider) {
        this.jwtTokenProvider = jwtTokenProvider;
    }

    public String buildTicketPayload(Booking booking) {
        Long eventId = booking.getEvent() != null ? booking.getEvent().getId() : 0L;
        String status = booking.getStatus() != null ? booking.getStatus().name() : "UNKNOWN";
        String canonical = String.format(
                "FOOTBALLTIX|REF:%s|EVENT:%d|QTY:%d|STATUS:%s",
                booking.getBookingReference(),
                eventId,
                booking.getNumberOfTickets(),
                status);
        String signature = computeHmacHex(canonical);
        return canonical + SIG_SEPARATOR + signature;
    }

    /**
     * Verifies the constant-time HMAC-SHA256 signature embedded in a decoded QR ticket payload.
     */
    public boolean verifyTicketPayload(String payload) {
        if (payload == null || !payload.contains(SIG_SEPARATOR)) {
            return false;
        }
        int sepIdx = payload.lastIndexOf(SIG_SEPARATOR);
        String canonical = payload.substring(0, sepIdx);
        String providedSig = payload.substring(sepIdx + SIG_SEPARATOR.length()).trim().toLowerCase(Locale.ROOT);
        if (canonical.isEmpty() || providedSig.isEmpty()) {
            return false;
        }
        String expectedSig = computeHmacHex(canonical);
        return MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                providedSig.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Extracts the booking reference (REF:...) from a QR ticket payload.
     */
    public String extractBookingReference(String payload) {
        if (payload == null || payload.isBlank()) {
            return null;
        }
        for (String part : payload.split("\\|")) {
            if (part.startsWith("REF:") && part.length() > 4) {
                return part.substring(4).trim();
            }
        }
        return null;
    }

    private String computeHmacHex(String canonicalPayload) {
        try {
            byte[] keyBytes = jwtTokenProvider.deriveDomainKey(QR_KEY_DOMAIN);
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(keyBytes, HMAC_ALGORITHM));
            byte[] fullDigest = mac.doFinal(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            // Encode 128-bit truncated HMAC tag (32 hex chars) for compact scannable QR density
            StringBuilder sb = new StringBuilder(32);
            for (int i = 0; i < 16; i++) {
                sb.append(String.format("%02x", fullDigest[i]));
            }
            return sb.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to sign QR ticket payload", e);
        }
    }

    public byte[] generateQrCodePng(String payload, int size) {
        int clampedSize = Math.max(120, Math.min(size, 600));
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name());
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);

        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix bitMatrix = writer.encode(payload, BarcodeFormat.QR_CODE, clampedSize, clampedSize, hints);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(bitMatrix, "PNG", outputStream);
            return outputStream.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Failed to generate QR code", e);
        }
    }
}
