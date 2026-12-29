package com.example.ticketbooking;

import com.example.ticketbooking.dto.BookingRequestDTO;
import com.example.ticketbooking.dto.EventDTO;
import com.example.ticketbooking.entity.Booking;
import com.example.ticketbooking.entity.Event;
import com.example.ticketbooking.entity.League;
import com.example.ticketbooking.entity.User;
import com.example.ticketbooking.repository.BookingRepository;
import com.example.ticketbooking.repository.EventRepository;
import com.example.ticketbooking.repository.LeagueRepository;
import com.example.ticketbooking.repository.UserRepository;
import com.example.ticketbooking.service.BookingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "midtrans.server-key=",
        "midtrans.client-key=",
        "app.rate-limit.max-requests-per-minute=200",
        "app.rate-limit.max-requests-per-hour=1000",
        "app.bookings.expiration-sweep-ms=3600000"
})
@AutoConfigureMockMvc
class FunctionalIntegrityTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private LeagueRepository leagueRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private com.example.ticketbooking.service.QrCodeService qrCodeService;

    @Test
    void concurrentBookingsNeverOversellAvailableSeats() throws Exception {
        User buyer = registerAndFetchUser("conc", "Strong#Pass92");

        Event limitedEvent = new Event();
        limitedEvent.setTitle("Final Derby Limited " + UUID.randomUUID().toString().substring(0, 6));
        limitedEvent.setDescription("Concurrency test match");
        limitedEvent.setVenue("Test Arena");
        limitedEvent.setEventDate(LocalDateTime.now().plusDays(10));
        limitedEvent.setTotalSeats(5);
        limitedEvent.setAvailableSeats(5);
        limitedEvent.setPrice(new BigDecimal("500000.00"));
        limitedEvent.setStatus(Event.EventStatus.ACTIVE);
        limitedEvent = eventRepository.save(limitedEvent);

        Long eventId = limitedEvent.getId();
        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    BookingRequestDTO req = new BookingRequestDTO();
                    req.setEventId(eventId);
                    req.setNumberOfTickets(2);
                    bookingService.createBooking(req, buyer.getId());
                    successCount.incrementAndGet();
                } catch (Exception ex) {
                    failureCount.incrementAndGet();
                }
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        executor.shutdownNow();

        Event afterEvent = eventRepository.findById(eventId).orElseThrow();
        // With 5 seats and 2 tickets per booking, at most 2 bookings (4 seats) can succeed, leaving 1 seat
        assertThat(successCount.get()).isEqualTo(2);
        assertThat(failureCount.get()).isEqualTo(threads - 2);
        assertThat(afterEvent.getAvailableSeats()).isEqualTo(1);
    }

    @Test
    void updateEventPreservesBookedSeatsAndRejectsShrinkingBelowBooked() throws Exception {
        User buyer = registerAndFetchUser("upd", "Strong#Pass92");
        String adminToken = loginAndGetToken("Alogo12", "Alogo.situ24");
        League league = leagueRepository.findAll().get(0);

        Event event = new Event();
        event.setTitle("Seat Preservation Match");
        event.setDescription("Initial description");
        event.setVenue("Main Stadium");
        event.setEventDate(LocalDateTime.now().plusDays(14));
        event.setTotalSeats(10);
        event.setAvailableSeats(10);
        event.setPrice(new BigDecimal("250000.00"));
        event.setLeague(league);
        event.setStatus(Event.EventStatus.ACTIVE);
        event = eventRepository.save(event);

        // Book 4 seats -> availableSeats becomes 6
        BookingRequestDTO req = new BookingRequestDTO();
        req.setEventId(event.getId());
        req.setNumberOfTickets(4);
        bookingService.createBooking(req, buyer.getId());

        // Attempt to shrink totalSeats to 3 (< 4 already booked) -> must fail with 400
        EventDTO shrinkDto = new EventDTO(
                event.getId(),
                event.getTitle(),
                event.getDescription(),
                event.getVenue(),
                event.getEventDate(),
                3,
                event.getPrice(),
                event.getImageUrl(),
                league.getId());

        mockMvc.perform(put("/api/events/" + event.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(shrinkDto)))
                .andExpect(status().isBadRequest());

        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(6);

        // Expand totalSeats to 15 -> availableSeats must become 15 - 4 = 11 (NOT reset to 15)
        EventDTO expandDto = new EventDTO(
                event.getId(),
                "Seat Preservation Match Updated",
                event.getDescription(),
                event.getVenue(),
                event.getEventDate(),
                15,
                event.getPrice(),
                event.getImageUrl(),
                league.getId());

        mockMvc.perform(put("/api/events/" + event.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(expandDto)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSeats").value(15))
                .andExpect(jsonPath("$.availableSeats").value(11))
                .andExpect(jsonPath("$.leagueName").value(league.getName()));
    }

    @Test
    void cannotBookPastOrCancelledEvent() throws Exception {
        User buyer = registerAndFetchUser("past", "Strong#Pass92");
        String buyerToken = loginAndGetToken(buyer.getUsername(), "Strong#Pass92");

        Event pastEvent = new Event();
        pastEvent.setTitle("Past Match");
        pastEvent.setVenue("Old Stadium");
        pastEvent.setEventDate(LocalDateTime.now().minusDays(2));
        pastEvent.setTotalSeats(100);
        pastEvent.setAvailableSeats(100);
        pastEvent.setPrice(new BigDecimal("100000.00"));
        pastEvent.setStatus(Event.EventStatus.ACTIVE);
        pastEvent = eventRepository.save(pastEvent);

        Event cancelledEvent = new Event();
        cancelledEvent.setTitle("Cancelled Match");
        cancelledEvent.setVenue("Closed Stadium");
        cancelledEvent.setEventDate(LocalDateTime.now().plusDays(5));
        cancelledEvent.setTotalSeats(100);
        cancelledEvent.setAvailableSeats(100);
        cancelledEvent.setPrice(new BigDecimal("100000.00"));
        cancelledEvent.setStatus(Event.EventStatus.CANCELLED);
        cancelledEvent = eventRepository.save(cancelledEvent);

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", pastEvent.getId(), "numberOfTickets", 1))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", cancelledEvent.getId(), "numberOfTickets", 1))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchSupportsLeagueFilterAndExposesAvailableSeats() throws Exception {
        mockMvc.perform(get("/api/events/search").param("league", "laliga"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].availableSeats").isNumber())
                .andExpect(jsonPath("$[0].leagueName").value("La Liga"));

        mockMvc.perform(get("/api/events/league/champions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].leagueName").value("UEFA Champions League"));
    }

    @Test
    void ticketQrEndpointReturnsScannableIsoQrCodeAndEnforcesOwnership() throws Exception {
        User owner = registerAndFetchUser("qrowner", "Strong#Pass92");
        User intruder = registerAndFetchUser("qrintruder", "Strong#Pass92");
        String ownerToken = loginAndGetToken(owner.getUsername(), "Strong#Pass92");
        String intruderToken = loginAndGetToken(intruder.getUsername(), "Strong#Pass92");
        String cashierToken = loginAndGetToken("cashier1", "Alogo.situ24");

        Event event = eventRepository.findAll().stream()
                .filter(e -> e.getStatus() == Event.EventStatus.ACTIVE && e.getEventDate().isAfter(LocalDateTime.now()) && e.getAvailableSeats() >= 2)
                .findFirst()
                .orElseThrow();

        MvcResult createRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingDate").isNotEmpty())
                .andReturn();

        JsonNode bookingJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        long bookingId = bookingJson.get("id").asLong();
        String bookingRef = bookingJson.get("bookingReference").asText();

        // Another user cannot fetch owner's ticket QR (403 Forbidden)
        mockMvc.perform(get("/api/bookings/" + bookingRef + "/qr")
                        .header("Authorization", "Bearer " + intruderToken))
                .andExpect(status().isForbidden());

        // Unpaid PENDING booking must NOT receive an entry QR pass (409 Conflict)
        mockMvc.perform(get("/api/bookings/" + bookingRef + "/qr")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict());

        // Cashier confirms booking -> now QR entry pass is issued with HMAC-SHA256 signature
        mockMvc.perform(post("/api/bookings/" + bookingId + "/confirm")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // Cashier can fetch QR for verification/printing
        mockMvc.perform(get("/api/bookings/" + bookingRef + "/qr")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        // Owner fetches QR PNG and ZXing decodes it cleanly back to HMAC-signed payload
        MvcResult qrRes = mockMvc.perform(get("/api/bookings/" + bookingRef + "/qr")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andReturn();

        byte[] pngBytes = qrRes.getResponse().getContentAsByteArray();
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(pngBytes));
        assertThat(img).isNotNull();

        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img)));
        Result decoded = new MultiFormatReader().decode(bitmap, Map.of(DecodeHintType.PURE_BARCODE, Boolean.TRUE));
        Booking saved = bookingRepository.findByBookingReference(bookingRef).orElseThrow();
        String expectedPrefix = "FOOTBALLTIX|REF:" + bookingRef + "|EVENT:" + saved.getEvent().getId()
                + "|QTY:2|STATUS:CONFIRMED|SIG:";
        assertThat(decoded.getText()).startsWith(expectedPrefix);
        assertThat(qrCodeService.verifyTicketPayload(decoded.getText())).isTrue();
        assertThat(qrCodeService.verifyTicketPayload(decoded.getText().replace("QTY:2", "QTY:9"))).isFalse();
    }

    @Test
    void dashboardsLoadLazyEventTitlesAndAllowAdminOnCashierDashboard() throws Exception {
        User buyer = registerAndFetchUser("dash", "Strong#Pass92");
        String buyerToken = loginAndGetToken(buyer.getUsername(), "Strong#Pass92");
        String cashierToken = loginAndGetToken("cashier1", "Alogo.situ24");
        String adminToken = loginAndGetToken("Alogo12", "Alogo.situ24");

        Event event = eventRepository.findAll().stream()
                .filter(e -> e.getStatus() == Event.EventStatus.ACTIVE && e.getEventDate().isAfter(LocalDateTime.now()) && e.getAvailableSeats() >= 1)
                .findFirst()
                .orElseThrow();

        MvcResult createRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 1))))
                .andExpect(status().isOk())
                .andReturn();

        String bookingRef = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("bookingReference").asText();

        mockMvc.perform(get("/api/cashier/dashboard/bookings")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingReference == '" + bookingRef + "')].eventTitle",
                        org.hamcrest.Matchers.hasItem(event.getTitle())));

        mockMvc.perform(get("/api/cashier/dashboard/bookings")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingReference == '" + bookingRef + "')].eventTitle",
                        org.hamcrest.Matchers.hasItem(event.getTitle())));

        mockMvc.perform(get("/api/public/cashier/bookings")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.bookingReference == '" + bookingRef + "')].eventTitle",
                        org.hamcrest.Matchers.hasItem(event.getTitle())));

        mockMvc.perform(get("/api/user/dashboard/bookings")
                        .header("Authorization", "Bearer " + buyerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingReference").value(bookingRef))
                .andExpect(jsonPath("$[0].eventTitle").value(event.getTitle()));
    }

    @Test
    void staticPageControllersForwardToExistingStaticHtmlFiles() throws Exception {
        mockMvc.perform(get("/faq"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/faq.html"));

        mockMvc.perform(get("/terms"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/terms.html"));

        mockMvc.perform(get("/privacypolicy"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/privacy-policy.html"));
    }

    @Test
    void deletingBookingUserOrEventRestoresSeatsAndCleansWishlists() throws Exception {
        User buyer = registerAndFetchUser("delu", "Strong#Pass92");
        User wisher = registerAndFetchUser("delw", "Strong#Pass92");
        String buyerToken = loginAndGetToken(buyer.getUsername(), "Strong#Pass92");
        String wisherToken = loginAndGetToken(wisher.getUsername(), "Strong#Pass92");
        String adminToken = loginAndGetToken("Alogo12", "Alogo.situ24");

        Event event = new Event();
        event.setTitle("Delete Cascade Test Match " + UUID.randomUUID().toString().substring(0, 6));
        event.setDescription("Cascade cleanup test");
        event.setVenue("Test Stadium");
        event.setEventDate(LocalDateTime.now().plusDays(12));
        event.setTotalSeats(10);
        event.setAvailableSeats(10);
        event.setPrice(new BigDecimal("150000.00"));
        event.setStatus(Event.EventStatus.ACTIVE);
        event = eventRepository.save(event);

        // Add to buyer wishlist and create booking of 3 seats
        mockMvc.perform(post("/api/wishlist/add")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId()))))
                .andExpect(status().isOk());

        MvcResult bookRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 3))))
                .andExpect(status().isOk())
                .andReturn();
        long bookingId = objectMapper.readTree(bookRes.getResponse().getContentAsString()).get("id").asLong();
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(7);

        // Deleting booking restores seats to 10
        mockMvc.perform(delete("/api/admin/bookings/" + bookingId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(10);

        // Book 2 seats again, then delete user -> cleans wishlist & restores seats to 10
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + buyerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 2))))
                .andExpect(status().isOk());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(8);

        mockMvc.perform(delete("/api/admin/users/" + buyer.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(10);

        // Another user wishlists the event, then admin deletes event -> succeeds cleanly
        mockMvc.perform(post("/api/wishlist/add")
                        .header("Authorization", "Bearer " + wisherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId()))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/events/" + event.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/events/" + event.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void gateQrCheckInVerifiesHmacPreventsDoubleEntryAndHandlesConcurrency() throws Exception {
        User fan = registerAndFetchUser("gatefan", "Strong#Pass92");
        String fanToken = loginAndGetToken(fan.getUsername(), "Strong#Pass92");
        String cashierToken = loginAndGetToken("cashier1", "Alogo.situ24");

        Event event = eventRepository.findAll().stream()
                .filter(e -> e.getStatus() == Event.EventStatus.ACTIVE
                        && e.getEventDate().isAfter(LocalDateTime.now())
                        && e.getAvailableSeats() >= 4)
                .findFirst()
                .orElseThrow();

        MvcResult createRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 2))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode createdJson = objectMapper.readTree(createRes.getResponse().getContentAsString());
        long bookingId = createdJson.get("id").asLong();
        String bookingRef = createdJson.get("bookingReference").asText();

        // Unpaid PENDING booking must be rejected at gate (409 Conflict)
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("bookingReference", bookingRef))))
                .andExpect(status().isConflict());

        // Confirm booking as cashier and retrieve real HMAC-signed QR payload via ZXing
        mockMvc.perform(post("/api/bookings/" + bookingId + "/confirm")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk());

        MvcResult qrRes = mockMvc.perform(get("/api/bookings/" + bookingRef + "/qr")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isOk())
                .andReturn();

        BufferedImage img = ImageIO.read(new ByteArrayInputStream(qrRes.getResponse().getContentAsByteArray()));
        Result decoded = new MultiFormatReader()
                .decode(new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img))));
        String signedPayload = decoded.getText();

        // Regular USER cannot invoke gate check-in (403 Forbidden)
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("qrPayload", signedPayload))))
                .andExpect(status().isForbidden());

        // Tampered QR payload must be rejected with 400 Bad Request
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "qrPayload", signedPayload.replace("QTY:2", "QTY:9")))))
                .andExpect(status().isBadRequest());

        // Unknown booking reference returns 404 Not Found
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("bookingReference", "BK-NONEXISTENT-9999"))))
                .andExpect(status().isNotFound());

        // First valid gate scan admits the attendee and stamps audit fields
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("qrPayload", signedPayload))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingReference").value(bookingRef))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.signatureVerified").value(true))
                .andExpect(jsonPath("$.checkedInBy").value("cashier1"))
                .andExpect(jsonPath("$.checkedInAt").isNotEmpty());

        // Second scan of the same ticket must be rejected (409 Conflict)
        mockMvc.perform(post("/api/cashier/dashboard/check-in")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("qrPayload", signedPayload))))
                .andExpect(status().isConflict());

        // Already checked-in ticket cannot be cancelled afterward (400 Bad Request)
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isBadRequest());

        // Cashier booking lookup reflects COMPLETED + checkedInAt + checkedInBy
        mockMvc.perform(get("/api/cashier/dashboard/bookings/" + bookingRef)
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.checkedInBy").value("cashier1"))
                .andExpect(jsonPath("$.checkedInAt").isNotEmpty());

        // Concurrent double-scan race test: only 1 of 4 simultaneous gate scanners may succeed
        MvcResult createRes2 = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 1))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode createdJson2 = objectMapper.readTree(createRes2.getResponse().getContentAsString());
        long bookingId2 = createdJson2.get("id").asLong();
        String bookingRef2 = createdJson2.get("bookingReference").asText();

        mockMvc.perform(post("/api/bookings/" + bookingId2 + "/confirm")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk());

        Booking confirmedBooking2 = bookingRepository.findByBookingReference(bookingRef2).orElseThrow();
        String signedPayload2 = qrCodeService.buildTicketPayload(confirmedBooking2);

        int scanners = 4;
        ExecutorService executor = Executors.newFixedThreadPool(scanners);
        CountDownLatch ready = new CountDownLatch(scanners);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger admitted = new AtomicInteger(0);
        AtomicInteger rejected = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < scanners; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    bookingService.checkInTicket(signedPayload2, null, "cashier1");
                    admitted.incrementAndGet();
                } catch (IllegalStateException ex) {
                    rejected.incrementAndGet();
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        executor.shutdownNow();

        assertThat(admitted.get()).isEqualTo(1);
        assertThat(rejected.get()).isEqualTo(scanners - 1);

        Booking afterRace = bookingRepository.findByBookingReference(bookingRef2).orElseThrow();
        assertThat(afterRace.getStatus()).isEqualTo(Booking.BookingStatus.COMPLETED);
        assertThat(afterRace.getCheckedInBy()).isEqualTo("cashier1");
        assertThat(afterRace.getCheckedInAt()).isNotNull();
    }

    @Test
    void bookingIdempotencyKeyReplaysSafelyRejectsPayloadMismatchAndHandlesConcurrentRetries() throws Exception {
        User fan = registerAndFetchUser("idemp", "Strong#Pass92");
        String fanToken = loginAndGetToken(fan.getUsername(), "Strong#Pass92");

        Event event = new Event();
        event.setTitle("Idempotency Match " + UUID.randomUUID().toString().substring(0, 6));
        event.setDescription("Idempotency replay and race test");
        event.setVenue("Replay Stadium");
        event.setEventDate(LocalDateTime.now().plusDays(15));
        event.setTotalSeats(10);
        event.setAvailableSeats(10);
        event.setPrice(new BigDecimal("300000.00"));
        event.setStatus(Event.EventStatus.ACTIVE);
        event = eventRepository.save(event);

        // Malformed Idempotency-Key (< 8 chars) rejected with 400
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .header("Idempotency-Key", "short")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 2))))
                .andExpect(status().isBadRequest());

        String key = "bk-idem-" + UUID.randomUUID();
        String payload = objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 2));

        // First call creates booking and deducts 2 seats (10 -> 8)
        MvcResult firstRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("X-Idempotent-Replayed"))
                .andReturn();
        JsonNode firstJson = objectMapper.readTree(firstRes.getResponse().getContentAsString());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(8);

        // Retry with identical Idempotency-Key + payload returns exact same booking without deducting more seats
        MvcResult replayRes = mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Idempotent-Replayed", "true"))
                .andReturn();
        JsonNode replayJson = objectMapper.readTree(replayRes.getResponse().getContentAsString());
        assertThat(replayJson.get("id").asLong()).isEqualTo(firstJson.get("id").asLong());
        assertThat(replayJson.get("bookingReference").asText()).isEqualTo(firstJson.get("bookingReference").asText());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(8);

        // Reusing the same Idempotency-Key with a different ticket quantity returns 409 Conflict
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", "Bearer " + fanToken)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("eventId", event.getId(), "numberOfTickets", 3))))
                .andExpect(status().isConflict());
        assertThat(eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats()).isEqualTo(8);

        // Concurrent identical retries with a fresh Idempotency-Key create exactly 1 booking and deduct seats once (8 -> 6)
        Long eventId = event.getId();
        String raceKey = "bk-race-" + UUID.randomUUID();
        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<BookingService.BookingCreationResult>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                BookingRequestDTO req = new BookingRequestDTO();
                req.setEventId(eventId);
                req.setNumberOfTickets(2);
                return bookingService.createBookingWithIdempotency(req, fan.getId(), raceKey);
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        int freshCreated = 0;
        int replayedCount = 0;
        java.util.Set<String> refs = new java.util.HashSet<>();
        for (Future<BookingService.BookingCreationResult> f : futures) {
            BookingService.BookingCreationResult res = f.get(15, TimeUnit.SECONDS);
            refs.add(res.booking().getBookingReference());
            if (res.replayed()) {
                replayedCount++;
            } else {
                freshCreated++;
            }
        }
        executor.shutdownNow();

        assertThat(refs).hasSize(1);
        assertThat(freshCreated).isEqualTo(1);
        assertThat(replayedCount).isEqualTo(threads - 1);
        assertThat(eventRepository.findById(eventId).orElseThrow().getAvailableSeats()).isEqualTo(6);
    }

    @Test
    void csvBookingExportAndPagedEventsEndpointWorkEndToEnd() throws Exception {
        User fan = registerAndFetchUser("csvfan", "Strong#Pass92");
        String fanToken = loginAndGetToken(fan.getUsername(), "Strong#Pass92");
        String cashierToken = loginAndGetToken("cashier1", "Alogo.situ24");
        String adminToken = loginAndGetToken("Alogo12", "Alogo.situ24");

        // Regular USER cannot export bookings CSV (403 Forbidden)
        mockMvc.perform(get("/api/admin/bookings/export")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/cashier/dashboard/bookings/export")
                        .header("Authorization", "Bearer " + fanToken))
                .andExpect(status().isForbidden());

        // CASHIER cannot access ADMIN export (403), but CAN access cashier export (200 text/csv)
        mockMvc.perform(get("/api/admin/bookings/export")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isForbidden());

        MvcResult cashierCsv = mockMvc.perform(get("/api/cashier/dashboard/bookings/export")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("cashier-bookings.csv")))
                .andReturn();
        assertThat(cashierCsv.getResponse().getContentAsString())
                .startsWith("booking_reference,username,event_title,venue,number_of_tickets,total_amount,status");

        // ADMIN export succeeds with formula-sanitized CSV header
        MvcResult adminCsv = mockMvc.perform(get("/api/admin/bookings/export")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        assertThat(adminCsv.getResponse().getContentAsString())
                .startsWith("booking_reference,username,event_title,venue");

        // Paginated fixtures API clamps size and validates sortBy allowlist
        mockMvc.perform(get("/api/events/paged")
                        .param("page", "0")
                        .param("size", "5")
                        .param("sortBy", "price")
                        .param("sortDir", "desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.sortBy").value("price"))
                .andExpect(jsonPath("$.sortDir").value("desc"))
                .andExpect(jsonPath("$.totalItems").value(org.hamcrest.Matchers.greaterThanOrEqualTo(12)))
                .andExpect(jsonPath("$.items.length()").value(5));

        mockMvc.perform(get("/api/events/paged")
                        .param("size", "500")
                        .param("sortBy", "invalidField"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.sortBy").value("eventDate"));
    }

    private User registerAndFetchUser(String prefix, String password) throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String username = prefix + "_" + suffix;
        String payload = objectMapper.writeValueAsString(Map.of(
                "username", username,
                "email", username + "@example.com",
                "password", password,
                "fullName", prefix + " Tester",
                "phoneNumber", "08123456780"
        ));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());

        return userRepository.findByUsername(username).orElseThrow();
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("accessToken").asText();
    }
}
