package com.travelplatform.connector.aerticket;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * An in-process stand-in for AerTicket's flights API, following its documentation: sessions,
 * polled search results, fare details, pricing with booking requirements, one booking per session,
 * duplicate-passenger rejection, wallet purchase with asynchronous ticketing, book breaks,
 * soft failures, ticket status and cancellation.
 *
 * <p>Scenarios are chosen by the first traveller's last name, the way airline sandboxes do:
 * {@code Soldout} fails ticketing, {@code Slow} keeps ticketing in progress for a while,
 * {@code Softfail} reports a soft failure that later confirms, {@code Fareup} / {@code Faredown}
 * pause ticketing for a fare change, {@code Timechange} pauses for a schedule change.
 */
final class AerTicketStandIn implements AutoCloseable {

    static final String REFRESH_TOKEN = "stand-in-refresh-token";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    record Flight(String carrier, String airline, String number, String from, String to, String departs, String arrives) {}

    /** The schedule: DEL-BOM direct flights and one connection via AMD. Times are local (IST). */
    private static final List<List<Flight>> SCHEDULE = List.of(
            List.of(new Flight("6E", "IndiGo", "2001", "DEL", "BOM", "06:00", "08:10")),
            List.of(new Flight("AI", "Air India", "805", "DEL", "BOM", "09:00", "11:15")),
            List.of(new Flight("6E", "IndiGo", "512", "DEL", "AMD", "13:00", "14:30"),
                    new Flight("6E", "IndiGo", "77", "AMD", "BOM", "15:30", "16:45")));
    private static final int[] BASE_PRICES = {4200, 5100, 3900};

    final class Session {
        final String id = UUID.randomUUID().toString();
        volatile Instant expiresAt = Instant.now().plusSeconds(900);
        final JsonNode search;
        final String fareType;
        final Map<String, Integer> segments = new ConcurrentHashMap<>(); // segment id -> schedule index
        final Map<String, String[]> fares = new ConcurrentHashMap<>();    // fare id -> {segment id, family}
        final AtomicInteger polls = new AtomicInteger();
        volatile String bookingId;

        Session(JsonNode search) {
            this.search = search;
            this.fareType = search.path("fare_type").asString();
        }

        boolean expired() {
            return !Instant.now().isBefore(expiresAt);
        }
    }

    final class Booking {
        final String id = UUID.randomUUID().toString();
        final String itineraryId = UUID.randomUUID().toString();
        final Session session;
        final String segmentId;
        final String family;
        final BigDecimal amount;
        final JsonNode pax;
        final List<String> paxIds = new ArrayList<>();
        final Map<String, String> cancellationIds = new ConcurrentHashMap<>();
        volatile String status = "Enquiry";
        volatile boolean softFail;
        volatile boolean bookBreak;
        volatile Boolean breakAnswer;
        volatile int statusPolls;
        volatile String pnr;
        final String scenario;

        Booking(Session session, String segmentId, String family, BigDecimal amount, JsonNode pax) {
            this.session = session;
            this.segmentId = segmentId;
            this.family = family;
            this.amount = amount;
            this.pax = pax;
            for (int i = 0; i < pax.size(); i++) {
                paxIds.add(UUID.randomUUID().toString());
            }
            this.scenario = pax.get(0).path("lastName").asString("");
        }
    }

    private final HttpServer server;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final Map<String, Booking> bookings = new ConcurrentHashMap<>();
    private final Set<String> accessTokens = ConcurrentHashMap.newKeySet();
    final List<String> calls = new CopyOnWriteArrayList<>();
    final List<JsonNode> purchaseBodies = new CopyOnWriteArrayList<>();

    /** Booking requirements AerTicket would return in air_validations. */
    final Map<String, Boolean> validations = new ConcurrentHashMap<>(Map.of("isTitle", true, "isGender", true, "isNat", true));
    volatile BigDecimal walletBalance = new BigDecimal("1000000");
    /** Polls of flight-search-data before results are complete. */
    volatile int pollsUntilComplete = 2;
    /** Added to the fare at pricing time, to simulate the airline moving the price. */
    volatile BigDecimal priceDrift = BigDecimal.ZERO;
    /** Purchase-status polls a "Slow" booking stays in progress. */
    volatile int slowPolls = 1_000;

    AerTicketStandIn() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", this::handle);
        server.start();
    }

    URI baseUrl() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api");
    }

    int count(String path) {
        return (int) calls.stream().filter(path::equals).count();
    }

    void expireSessions() {
        sessions.values().forEach(s -> s.expiresAt = Instant.now().minusSeconds(1));
    }

    void revokeAccessTokens() {
        accessTokens.clear();
    }

    Booking booking(String id) {
        return bookings.get(id);
    }

    /** The airline settles a pending booking. */
    void settle(String bookingId, boolean confirmed) {
        Booking b = bookings.get(bookingId);
        b.softFail = false;
        b.status = confirmed ? "Confirmed" : "Ticketing-Failed";
        if (confirmed) {
            b.pnr = pnrFor(b);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }

    // ------------------------------------------------------------------ dispatch

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath().substring("/api".length());
        calls.add(path);
        try {
            JsonNode body = readBody(exchange);
            if (path.equals("/auth/token/refresh")) {
                refresh(exchange, body);
                return;
            }
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            if (auth == null || !accessTokens.contains(auth.replace("Bearer ", ""))) {
                send(exchange, 401, JSON.createObjectNode().put("detail", "Given token not valid for any token type"));
                return;
            }
            switch (path) {
                case "/flights/flight-search" -> search(exchange, body);
                case "/flights/flight-search-data" -> searchData(exchange, body);
                case "/flights/fare-details" -> fareDetails(exchange, body);
                case "/flights/air-pricing" -> pricing(exchange, body);
                case "/flights/create-booking" -> createBooking(exchange, body);
                case "/flights/purchase" -> purchase(exchange, body);
                case "/flights/purchase-status" -> purchaseStatus(exchange, body);
                case "/flights/ticket-status" -> ticketStatus(exchange, body);
                case "/flights/cancellation-charges" -> charges(exchange, body);
                case "/flights/cancel-ticket" -> cancel(exchange, body);
                case "/flights/release-hold" -> send(exchange, 201, JSON.createObjectNode().put("status", "success"));
                default -> send(exchange, 404, JSON.createObjectNode().put("detail", "Not found"));
            }
        } catch (RuntimeException e) {
            send(exchange, 500, meta(JSON.createObjectNode(), true, "Exception occurred — Internal Server Error (500)."));
        }
    }

    private static JsonNode readBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readAllBytes();
        return bytes.length == 0 ? JSON.createObjectNode() : JSON.readTree(bytes);
    }

    private void refresh(HttpExchange exchange, JsonNode body) throws IOException {
        if (!REFRESH_TOKEN.equals(body.path("refresh").asString(""))) {
            send(exchange, 400, JSON.createObjectNode().put("error", "Invalid or expired refresh token"));
            return;
        }
        String access = "access-" + UUID.randomUUID();
        accessTokens.add(access);
        send(exchange, 200, JSON.createObjectNode().put("access", access)
                .put("expires_at", String.valueOf(Instant.now().plusSeconds(3600).getEpochSecond()) + ".251821"));
    }

    // ------------------------------------------------------------------ search

    private void search(HttpExchange exchange, JsonNode body) throws IOException {
        for (String field : new String[] {"journey_type", "journey_details", "passenger_details", "cabin_class", "fare_type",
                "preffered_airline", "is_direct_flight"}) {
            if (body.path(field).isMissingNode()) {
                send(exchange, 400, JSON.createObjectNode().put("status", "failure").put("session_id", "")
                        .put("info", "Missing required field: " + field));
                return;
            }
        }
        Session session = new Session(body);
        sessions.put(session.id, session);
        send(exchange, 201, JSON.createObjectNode().put("status", "success").put("session_id", session.id)
                .put("sessionCreatedAt", Instant.now().getEpochSecond()).put("sessionExpiresAt", session.expiresAt.getEpochSecond())
                .put("info", "Session created successfully."));
    }

    private Session liveSession(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = sessions.get(body.path("session_id").asString(""));
        if (session == null || session.expired()) {
            send(exchange, 400, meta(JSON.createObjectNode().put("status", "failure"), true, "Session expired. Please search again."));
            return null;
        }
        return session;
    }

    private void searchData(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = liveSession(exchange, body);
        if (session == null) {
            return;
        }
        JsonNode journey = session.search.path("journey_details").get(0);
        String from = journey.path("source_city").asString();
        String to = journey.path("destination_city").asString();
        String itineraryKey = from + "_" + to + "_" + journey.path("travel_date").asString().substring(0, 5).replace("-", "");
        int poll = session.polls.incrementAndGet();
        boolean complete = poll >= pollsUntilComplete;
        ObjectNode response = JSON.createObjectNode();
        ObjectNode results = response.putObject("flight_search_response");
        ArrayNode options = results.putArray(itineraryKey);
        if ("DEL".equals(from) && "BOM".equals(to)) {
            int shown = complete ? SCHEDULE.size() : 1;
            for (int n = 0; n < shown; n++) {
                final int i = n;
                String segmentId = session.segments.entrySet().stream().filter(e -> e.getValue() == i).map(Map.Entry::getKey)
                        .findFirst().orElse(null);
                if (segmentId == null) {
                    segmentId = "VEN-" + UUID.randomUUID() + "_$_SEG-" + UUID.randomUUID();
                    session.segments.put(segmentId, i);
                }
                ObjectNode option = options.addObject();
                writeFlights(option.putObject("flightSegments"), itineraryKey, i, journey.path("travel_date").asString());
                option.put("segmentID", segmentId);
                option.putObject("default_baggage").putObject(itineraryKey).put("checkInBag", "15 Kg (01 Piece only)").put("cabinBag", "7 Kg");
                BigDecimal total = fare(session, i, "Saver");
                option.put("offerFare", total).put("Discount", 0).put("publishFare", total).put("currency", "INR")
                        .put("Tax", tax(session)).put("IsLCC", true).put("isRefundable", false);
            }
        }
        results.putArray("itineraries").add(itineraryKey);
        results.putObject("search_metadata").put("error_status", false).put("is_complete", complete).put("is_data_change", true);
        meta(response, false, "");
        response.put("session_id", session.id);
        send(exchange, 200, response);
    }

    private void writeFlights(ObjectNode flightSegments, String tripKey, int index, String travelDate) {
        ArrayNode legs = flightSegments.putArray(tripKey);
        LocalDate date = LocalDate.parse(travelDate, DATE);
        for (Flight f : SCHEDULE.get(index)) {
            ObjectNode leg = legs.addObject().put("airlineCode", f.carrier()).put("airlineName", f.airline()).put("flightNumber", f.number())
                    .put("equipmentType", "320").put("validating_carrier", f.carrier());
            leg.putObject("departure").put("airportCode", f.from()).put("countryCode", "IN").put("country", "India").put("terminal", "1")
                    .put("departureDatetime", date + "T" + f.departs());
            leg.putObject("arrival").put("airportCode", f.to()).put("countryCode", "IN").put("country", "India").put("terminal", "2")
                    .put("arrivalDatetime", date + "T" + f.arrives());
            leg.put("durationInMinutes", 120).put("stop", 0).put("cabinClass", "ECONOMY").put("seatsRemaining", 9);
        }
    }

    /** Total for all passengers: adults full, children 75%, infants 10%, plus a fixed tax per seat. */
    private BigDecimal fare(Session session, int index, String family) {
        JsonNode pax = session.search.path("passenger_details");
        BigDecimal perAdult = BigDecimal.valueOf(BASE_PRICES[index]);
        if (!"Regular".equals(session.fareType)) {
            perAdult = perAdult.multiply(new BigDecimal("0.92"));
        }
        if ("Flexi".equals(family)) {
            perAdult = perAdult.multiply(new BigDecimal("1.18"));
        }
        BigDecimal base = perAdult.multiply(BigDecimal.valueOf(pax.path("adults").asInt()))
                .add(perAdult.multiply(new BigDecimal("0.75")).multiply(BigDecimal.valueOf(pax.path("children").asInt())))
                .add(perAdult.multiply(new BigDecimal("0.10")).multiply(BigDecimal.valueOf(pax.path("infants").asInt())));
        return base.setScale(0, RoundingMode.HALF_UP).add(tax(session));
    }

    private static BigDecimal tax(Session session) {
        JsonNode pax = session.search.path("passenger_details");
        return BigDecimal.valueOf(700L * (pax.path("adults").asInt() + pax.path("children").asInt()));
    }

    private void fareDetails(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = liveSession(exchange, body);
        if (session == null) {
            return;
        }
        String segmentId = body.path("segment_id").asString("");
        Integer index = session.segments.get(segmentId);
        if (index == null) {
            send(exchange, 400, meta(JSON.createObjectNode().put("status", "failure"), true, "Invalid segment_id"));
            return;
        }
        ObjectNode response = JSON.createObjectNode().put("session_id", session.id).put("status", "success");
        ArrayNode fares = response.putArray("fareDetails");
        for (String family : new String[] {"Saver", "Flexi"}) {
            String fareId = "FARE-" + UUID.randomUUID();
            session.fares.put(fareId, new String[] {segmentId, family});
            BigDecimal total = fare(session, index, family);
            ObjectNode fare = fares.addObject().put("fare_id", fareId).put("segment_id", segmentId)
                    .put("publishedFare", total).put("offeredFare", total).put("Discount", 0)
                    .put("fareType", "PUBLISHED").put("supplier_fareType", family).put("currency", "INR")
                    .put("isRefundable", "Flexi".equals(family));
            fare.putArray("fareBreakdown").addObject().put("passengerType", "adults")
                    .put("baseFare", total.subtract(tax(session))).put("tax", tax(session));
        }
        meta(response, false, "");
        send(exchange, 201, response);
    }

    private void pricing(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = liveSession(exchange, body);
        if (session == null) {
            return;
        }
        JsonNode selected = body.path("segments").get(0);
        String[] fare = session.fares.get(selected.path("fare_id").asString(""));
        if (fare == null || !fare[0].equals(selected.path("segment_id").asString(""))) {
            send(exchange, 400, meta(JSON.createObjectNode().put("status", "failed"), true, "Invalid fare_id or segment_id"));
            return;
        }
        int index = session.segments.get(fare[0]);
        JsonNode journey = session.search.path("journey_details").get(0);
        String itineraryKey = journey.path("source_city").asString() + "_" + journey.path("destination_city").asString() + "_"
                + journey.path("travel_date").asString().substring(0, 5).replace("-", "");
        BigDecimal total = fare(session, index, fare[1]).add(priceDrift);
        ObjectNode response = JSON.createObjectNode();
        ObjectNode pricing = response.putObject("flight_air_pricing");
        pricing.put("session_id", session.id).put("status", true);
        pricing.putArray("itineraries").add(itineraryKey);
        ObjectNode details = pricing.putObject("fareDetails").putObject(itineraryKey);
        details.put("fare_id", selected.path("fare_id").asString()).put("publishedFare", total).put("offeredFare", total)
                .put("Discount", 0).put("fareType", "PUBLISHED").put("supplier_fareType", fare[1]).put("currency", "INR")
                .put("isRefundable", "Flexi".equals(fare[1]));
        details.putArray("fareBreakdown").addObject().put("passengerType", "adults")
                .put("baseFare", total.subtract(tax(session))).put("tax", tax(session));
        details.putObject("default_baggage").putObject(itineraryKey).put("checkInBag", "Flexi".equals(fare[1]) ? "25 Kg" : "15 Kg")
                .put("cabinBag", "7 Kg");
        ObjectNode air = pricing.putObject("air_validations");
        validations.forEach(air::put);
        air.putObject("pp_info").put("isPPN", true).put("aii", false);
        pricing.putObject("itinerary_validations").putObject(itineraryKey).put("is_meal_mandatory", false)
                .put("is_seat_mandatory", false).put("is_baggage_mandatory", false).put("cancel_available", true);
        ObjectNode trip = pricing.putObject(itineraryKey);
        writeFlights(trip.putObject("flightSegments"), itineraryKey, index, journey.path("travel_date").asString());
        trip.put("segmentID", fare[0]).put("isLCC", true);
        pricing.put("IsPriceChanged", priceDrift.signum() != 0);
        response.put("status", "success");
        meta(response, false, "Updated fare fetched successfully.");
        response.put("session_id", session.id);
        send(exchange, 200, response);
    }

    // ------------------------------------------------------------------ booking

    private void createBooking(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = liveSession(exchange, body);
        if (session == null) {
            return;
        }
        if (session.bookingId != null) {
            Booking existing = bookings.get(session.bookingId);
            send(exchange, 200, meta(JSON.createObjectNode().put("session_id", session.id).put("booking_id", existing.id)
                    .put("display", "FLT26-0000-0001").put("status", true), false, "Booking has been created successfully"));
            return;
        }
        JsonNode pax = body.path("pax_details");
        ObjectNode errors = JSON.createObjectNode();
        for (JsonNode p : pax) {
            if (p.path("title").asString("").isBlank() || p.path("gender").asString("").isBlank()) {
                errors.put("title", "Title and gender are required");
            }
            if (Boolean.TRUE.equals(validations.get("isNat")) && p.path("nationality").asString("").isBlank()) {
                errors.put("nationality", "Nationality is required");
            }
        }
        JsonNode selected = body.path("segments").get(0);
        String[] fare = session.fares.get(selected.path("fare_id").asString(""));
        if (fare == null) {
            errors.put("fare_id", "Invalid fare_id");
        }
        if (!errors.isEmpty()) {
            ObjectNode reply = JSON.createObjectNode().put("session_id", session.id).put("booking_id", "").put("status", false);
            ObjectNode meta = reply.putObject("response_meta_data").put("session_break", true)
                    .put("info", "Invalid request. Please review the entered details");
            meta.set("errors", errors);
            send(exchange, 400, reply);
            return;
        }
        if (isDuplicate(session, fare[0], pax)) {
            send(exchange, 400, meta(JSON.createObjectNode().put("session_id", session.id).put("booking_id", "").put("status", false),
                    true, "Duplicate booking: a passenger already has a booking on this flight"));
            return;
        }
        Booking booking = new Booking(session, fare[0], fare[1], fare(session, session.segments.get(fare[0]), fare[1]).add(priceDrift), pax);
        bookings.put(booking.id, booking);
        session.bookingId = booking.id;
        send(exchange, 200, meta(JSON.createObjectNode().put("session_id", session.id).put("booking_id", booking.id)
                .put("display", "FLT26-0000-0001").put("status", true), false, "Booking has been created successfully"));
    }

    private boolean isDuplicate(Session session, String segmentId, JsonNode pax) {
        int index = session.segments.get(segmentId);
        String date = session.search.path("journey_details").get(0).path("travel_date").asString();
        Set<String> names = new HashSet<>();
        pax.forEach(p -> names.add(p.path("firstName").asString() + " " + p.path("lastName").asString()));
        for (Booking b : bookings.values()) {
            boolean active = !b.status.equals("Enquiry") && !b.status.equals("Ticketing-Failed") && b.cancellationIds.isEmpty();
            boolean sameFlight = b.session.segments.get(b.segmentId) == index
                    && b.session.search.path("journey_details").get(0).path("travel_date").asString().equals(date);
            if (active && sameFlight) {
                for (JsonNode p : b.pax) {
                    if (names.contains(p.path("firstName").asString() + " " + p.path("lastName").asString())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void purchase(HttpExchange exchange, JsonNode body) throws IOException {
        purchaseBodies.add(body);
        Booking b = bookings.get(body.path("booking_id").asString(""));
        if (b == null) {
            send(exchange, 400, meta(JSON.createObjectNode().put("status", false), true, "Invalid booking_id"));
            return;
        }
        if (body.path("book_break").asBoolean(false)) {
            b.breakAnswer = body.path("book_proceed").asBoolean(false);
            b.bookBreak = false;
            if (b.breakAnswer) {
                b.status = "Confirmed";
                b.pnr = pnrFor(b);
            } else {
                b.status = "Ticketing-Failed";
            }
            send(exchange, 200, meta(JSON.createObjectNode().put("status", true), false, "Ticket purchase request received."));
            return;
        }
        if (!b.status.equals("Enquiry")) {
            send(exchange, 200, meta(JSON.createObjectNode().put("status", false), false, "Purchase request already received"));
            return;
        }
        if (walletBalance.compareTo(b.amount) < 0) {
            send(exchange, 201, meta(JSON.createObjectNode().put("status", false), false, "Insufficient Balance"));
            return;
        }
        walletBalance = walletBalance.subtract(b.amount);
        b.status = "Ticketing-Initiated";
        switch (b.scenario) {
            case "Soldout" -> b.status = "Ticketing-Failed";
            case "Softfail" -> {
                b.status = "Ticketing-Failed";
                b.softFail = true;
            }
            case "Fareup", "Faredown", "Timechange" -> b.bookBreak = true;
            case "Slow" -> { }
            default -> {
                b.status = "Confirmed";
                b.pnr = pnrFor(b);
            }
        }
        send(exchange, 200, meta(JSON.createObjectNode().put("status", true).put("gateway_url", "").put("payment_id", ""),
                false, "Ticket purchase request received."));
    }

    private static String pnrFor(Booking b) {
        return ("P" + Integer.toUnsignedString(b.id.hashCode(), 36).toUpperCase()).substring(0, 6);
    }

    private void purchaseStatus(HttpExchange exchange, JsonNode body) throws IOException {
        Session session = liveSession(exchange, body);
        if (session == null) {
            return;
        }
        Booking b = bookings.get(body.path("booking_id").asString(""));
        if (b == null) {
            send(exchange, 400, meta(JSON.createObjectNode().put("status", "failure"), true, "Invalid booking_id"));
            return;
        }
        b.statusPolls++;
        if ("Slow".equals(b.scenario) && b.status.equals("Ticketing-Initiated") && b.statusPolls > slowPolls) {
            b.status = "Confirmed";
            b.pnr = pnrFor(b);
        }
        String key = "DEL_BOM";
        ObjectNode reply = JSON.createObjectNode();
        String overall = switch (b.status) {
            case "Confirmed" -> "success";
            case "Ticketing-Failed" -> "failure";
            default -> "In-Progress";
        };
        reply.put("status", overall).put("info", overall.equals("failure") ? "Ticketing failed at the airline" : "")
                .put("is_soft_fail", b.softFail).put("book_break", b.bookBreak);
        ObjectNode details = reply.putObject("book_break_details");
        if (b.bookBreak) {
            details.put("isBookProceed", true).put("itinerary_id", b.itineraryId).put("alert", "")
                    .put("is_time_changed", "Timechange".equals(b.scenario))
                    .put("is_price_changed", !"Timechange".equals(b.scenario));
            details.putObject("fare").put("additional_amount", "Fareup".equals(b.scenario) ? 500 : "Faredown".equals(b.scenario) ? -100 : 0);
            details.putObject("baggage").put("is_baggage_changed", false);
        }
        reply.putArray("itineraries").add(key);
        reply.putObject(key).put("status", b.status).put("is_soft_fail", b.softFail);
        send(exchange, 200, reply);
    }

    private void ticketStatus(HttpExchange exchange, JsonNode body) throws IOException {
        Booking b = bookings.get(body.path("booking_id").asString(""));
        if (b == null) {
            send(exchange, 400, JSON.createObjectNode().put("status", "failure").put("info", "Invalid booking_id"));
            return;
        }
        String key = "DEL_BOM";
        ObjectNode reply = JSON.createObjectNode().put("status", "success").put("session_id", b.session.id).put("booking_id", b.id);
        ObjectNode d = reply.putObject("booking_details").putObject(key);
        d.put("status", b.status).put("is_soft_fail", b.softFail).put("is_book_break", b.bookBreak)
                .put("airline_pnr", b.pnr == null ? "N/A" : b.pnr).put("gds_pnr", "N/A")
                .put("cancel_available", true).put("paxwise_cancel", true).put("itinerary_id", b.itineraryId).put("error", "");
        reply.putObject("fareDetails").putObject(key).put("offeredFare", b.amount).put("publishedFare", b.amount)
                .put("seats_price", 0).put("meals_price", 0).put("baggage_price", 0).put("special_service_price", 0);
        ArrayNode pax = reply.putArray("pax_details");
        for (int i = 0; i < b.paxIds.size(); i++) {
            String id = b.paxIds.get(i);
            ObjectNode p = pax.addObject().put("id", id).put("firstName", b.pax.get(i).path("firstName").asString());
            p.putArray("TicketDetails").addObject().put("itinerary_id", b.itineraryId)
                    .put("cancellation_id", b.cancellationIds.getOrDefault(id, ""));
        }
        reply.putArray("itineraries").add(key);
        send(exchange, 201, reply);
    }

    private void charges(HttpExchange exchange, JsonNode body) throws IOException {
        Booking b = bookings.get(body.path("booking_id").asString(""));
        if (b == null || !b.status.equals("Confirmed")) {
            send(exchange, 201, JSON.createObjectNode().put("status", "failure").put("info", "Unable to raise amendment."));
            return;
        }
        send(exchange, 201, JSON.createObjectNode().put("status", "success").put("cancellation_charge", 3000)
                .put("refund_amount", b.amount.subtract(new BigDecimal("3000"))).put("currency", "INR"));
    }

    private void cancel(HttpExchange exchange, JsonNode body) throws IOException {
        Booking b = bookings.get(body.path("booking_id").asString(""));
        if (b == null || !b.status.equals("Confirmed") || !calls.contains("/flights/cancellation-charges")) {
            send(exchange, 201, JSON.createObjectNode().put("status", "failure").put("info", "Cancellation not allowed"));
            return;
        }
        String cancellationId = UUID.randomUUID().toString();
        for (JsonNode id : body.path("pax_ids")) {
            if (b.cancellationIds.putIfAbsent(id.asString(), cancellationId) != null) {
                send(exchange, 201, JSON.createObjectNode().put("status", "failure").put("info", "Cancellation already requested"));
                return;
            }
        }
        send(exchange, 201, JSON.createObjectNode().put("status", "success").put("cancellation_id", cancellationId)
                .put("info", "Cancellation request is pending at the supplier"));
    }

    // ------------------------------------------------------------------ helpers

    private static ObjectNode meta(ObjectNode reply, boolean sessionBreak, String info) {
        reply.putObject("response_meta_data").put("session_break", sessionBreak).put("info", info).putObject("errors");
        return reply;
    }

    private static void send(HttpExchange exchange, int status, JsonNode body) throws IOException {
        byte[] bytes = JSON.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
