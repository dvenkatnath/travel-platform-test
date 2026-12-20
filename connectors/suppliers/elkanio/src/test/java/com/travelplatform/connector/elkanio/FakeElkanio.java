package com.travelplatform.connector.elkanio;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * An in-process stand-in for ELKANIO's flight API, shaped after its published examples. Records
 * every request so tests can check what the connector sent.
 */
final class FakeElkanio implements AutoCloseable {

    static final String REFRESH = "test-refresh-token";

    record Call(String path, String authorization, JsonNode body) {}

    final List<Call> calls = new CopyOnWriteArrayList<>();
    final AtomicInteger tokenRefreshes = new AtomicInteger();
    final AtomicInteger bookingsCreated = new AtomicInteger();

    /** Test switches. */
    volatile boolean rejectIp;
    volatile boolean breakSearchSession;
    volatile boolean bookBreak;
    volatile int searchPollsBeforeComplete = 1;
    volatile int purchasePollsBeforeConfirmed = 1;
    volatile String currentAccess = "access-1";

    private final HttpServer server;
    private final JsonMapper json = JsonMapper.builder().build();
    private final Map<String, String> sessionDates = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> searchPolls = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> purchasePolls = new ConcurrentHashMap<>();
    private final Map<String, String> bookingStatus = new ConcurrentHashMap<>();

    FakeElkanio() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/api/", this::handle);
        server.start();
    }

    URI baseUri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api");
    }

    List<Call> callsTo(String path) {
        return calls.stream().filter(c -> c.path.equals(path)).toList();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath().substring("/api".length());
        String raw = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        JsonNode body = json.readTree(raw.isBlank() ? "{}" : raw);
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        calls.add(new Call(path, auth, body));

        if (rejectIp) {
            reply(ex, 403, json.createObjectNode().put("error", "Requests from IP address 198.51.100.7 are not allowed for this API account."));
            return;
        }
        if (path.equals("/auth/token/refresh")) {
            if (!REFRESH.equals(body.path("refresh").asString(""))) {
                reply(ex, 400, json.createObjectNode().put("error", "Invalid or expired refresh token"));
                return;
            }
            tokenRefreshes.incrementAndGet();
            reply(ex, 200, json.createObjectNode().put("access", currentAccess)
                    .put("expires_at", String.valueOf(Instant.now().plusSeconds(600).getEpochSecond()) + ".25"));
            return;
        }
        if (!("Bearer " + currentAccess).equals(auth)) {
            reply(ex, 401, json.createObjectNode().put("detail", "Given token not valid for any token type"));
            return;
        }
        switch (path) {
            case "/flights/flight-search" -> search(ex, body);
            case "/flights/flight-search-data" -> searchData(ex, body);
            case "/flights/fare-details" -> fareDetails(ex, body);
            case "/flights/air-pricing" -> airPricing(ex, body);
            case "/flights/create-booking" -> createBooking(ex, body);
            case "/flights/purchase" -> reply(ex, 200, json.createObjectNode().put("status", true)
                    .put("session_id", body.path("session_id").asString()));
            case "/flights/purchase-status" -> purchaseStatus(ex, body);
            case "/flights/ticket-status" -> ticketStatus(ex, body);
            case "/flights/cancel-ticket" -> {
                bookingStatus.put(body.path("booking_id").asString(), "Cancelled");
                reply(ex, 201, json.createObjectNode().put("status", "success").put("info", "Cancellation request is pending at the supplier end."));
            }
            default -> reply(ex, 404, json.createObjectNode().put("error", "no such path " + path));
        }
    }

    private void search(HttpExchange ex, JsonNode body) throws IOException {
        JsonNode journey = body.path("journey_details").path(0);
        String session = UUID.randomUUID().toString();
        sessionDates.put(session, journey.path("source_city").asString() + "_" + journey.path("destination_city").asString()
                + "_" + journey.path("travel_date").asString());
        long now = Instant.now().getEpochSecond();
        reply(ex, 201, json.createObjectNode().put("status", "success").put("session_id", session)
                .put("sessionCreatedAt", now).put("sessionExpiresAt", now + 900).put("info", "Session created successfully."));
    }

    private void searchData(HttpExchange ex, JsonNode body) throws IOException {
        String session = body.path("session_id").asString();
        if (breakSearchSession) {
            ObjectNode out = json.createObjectNode();
            out.putObject("flight_search_response");
            out.putObject("response_meta_data").put("session_break", true).put("info", "Session expired");
            reply(ex, 400, out);
            return;
        }
        String[] trip = sessionDates.get(session).split("_"); // DEL, BOM, dd-MM-yyyy
        String[] date = trip[2].split("-");
        String isoDate = date[2] + "-" + date[1] + "-" + date[0];
        String key = trip[0] + "_" + trip[1] + "_" + date[0] + date[1];
        int poll = searchPolls.computeIfAbsent(session, s -> new AtomicInteger()).incrementAndGet();
        boolean complete = poll > searchPollsBeforeComplete;

        ObjectNode out = json.createObjectNode().put("session_id", session);
        ObjectNode results = out.putObject("flight_search_response");
        ArrayNode options = results.putArray(key);
        options.add(option(key, trip[0], trip[1], isoDate, "6E", "2131", "07:15", "09:20", 125, 4821.5, 921.5, "SEG-a"));
        if (complete) {
            options.add(option(key, trip[0], trip[1], isoDate, "AI", "887", "10:00", "12:10", 130, 5390.0, 1004.0, "SEG-b"));
            // A connection through Jaipur, and one option the connector must skip (bad flight number).
            ObjectNode via = option(key, trip[0], "JAI", isoDate, "UK", "611", "15:00", "16:05", 65, 6120.0, 1100.0, "SEG-c");
            ((ArrayNode) via.path("flightSegments").path(key)).add(segment("UK", "612", "JAI", trip[1], isoDate, "17:00", "18:40", 100));
            options.add(via);
            options.add(option(key, trip[0], trip[1], isoDate, "XX", "not-a-number", "11:00", "13:00", 120, 1.0, 0.0, "SEG-bad"));
        }
        results.putArray("itineraries").add(key);
        results.putObject("search_metadata").put("error_status", false).put("is_complete", complete);
        out.putObject("response_meta_data").put("session_break", false).put("info", "");
        reply(ex, 200, out);
    }

    private ObjectNode option(String key, String from, String to, String date, String airline, String number,
                              String dep, String arr, int minutes, double fare, double tax, String seg) {
        ObjectNode o = json.createObjectNode();
        o.putObject("flightSegments").putArray(key).add(segment(airline, number, from, to, date, dep, arr, minutes));
        o.put("segmentID", "VEN-1_$_" + seg);
        o.putObject("default_baggage").putObject(key).put("checkInBag", "15 Kg (01 Piece only)").put("cabinBag", "7 Kg");
        o.put("offerFare", fare).put("publishFare", fare).put("Discount", 0.0).put("currency", "INR").put("Tax", tax)
                .put("IsLCC", true).put("isRefundable", true);
        return o;
    }

    private ObjectNode segment(String airline, String number, String from, String to, String date, String dep, String arr, int minutes) {
        ObjectNode s = json.createObjectNode().put("airlineCode", airline).put("airlineName", airline).put("flightNumber", number);
        s.putObject("departure").put("airportCode", from).put("countryCode", "IN").put("departureDatetime", date + "T" + dep);
        s.putObject("arrival").put("airportCode", to).put("countryCode", "IN").put("arrivalDatetime", date + "T" + arr);
        s.put("durationInMinutes", minutes).put("cabinClass", "ECONOMY").put("seatsRemaining", 7).put("stop", 0);
        return s;
    }

    private void fareDetails(HttpExchange ex, JsonNode body) throws IOException {
        ObjectNode out = json.createObjectNode().put("status", "success").put("session_id", body.path("session_id").asString());
        ArrayNode fares = out.putArray("fareDetails");
        fares.addObject().put("fare_id", "FARE-flexi").put("segment_id", body.path("segment_id").asString())
                .put("offeredFare", 6100.0).put("fareType", "PUBLISHED").put("supplier_fareType", "Flexi");
        fares.addObject().put("fare_id", "FARE-saver").put("segment_id", body.path("segment_id").asString())
                .put("offeredFare", 4890.0).put("fareType", "PUBLISHED").put("supplier_fareType", "Saver");
        out.putObject("response_meta_data").put("session_break", false);
        reply(ex, 201, out);
    }

    private void airPricing(HttpExchange ex, JsonNode body) throws IOException {
        String session = body.path("session_id").asString();
        String[] trip = sessionDates.get(session).split("_");
        String[] date = trip[2].split("-");
        String key = trip[0] + "_" + trip[1] + "_" + date[0] + date[1];
        ObjectNode out = json.createObjectNode().put("status", "success").put("session_id", session);
        ObjectNode pricing = out.putObject("flight_air_pricing");
        ObjectNode fare = pricing.putObject("fareDetails").putObject(key)
                .put("fare_id", body.path("segments").path(0).path("fare_id").asString())
                .put("offeredFare", 4890.0).put("publishedFare", 4890.0).put("supplier_fareType", "Saver")
                .put("currency", "INR").put("isRefundable", false);
        fare.putArray("fareBreakdown").addObject().put("passengerType", "adults").put("baseFare", 3900.0).put("tax", 990.0);
        fare.putObject("default_baggage").putObject(key).put("checkInBag", "15 Kg").put("cabinBag", "7 Kg");
        pricing.putArray("itineraries").add(key);
        out.putObject("response_meta_data").put("session_break", false);
        reply(ex, 200, out);
    }

    private void createBooking(HttpExchange ex, JsonNode body) throws IOException {
        bookingsCreated.incrementAndGet();
        String id = UUID.randomUUID().toString();
        bookingStatus.put(id, "In-Progress");
        ObjectNode out = json.createObjectNode().put("session_id", body.path("session_id").asString())
                .put("booking_id", id).put("display", "BTA26-0001").put("status", true);
        out.putObject("response_meta_data").put("session_break", false).put("info", "Booking has been created successfully");
        reply(ex, 200, out);
    }

    private void purchaseStatus(HttpExchange ex, JsonNode body) throws IOException {
        String id = body.path("booking_id").asString();
        int poll = purchasePolls.computeIfAbsent(id, s -> new AtomicInteger()).incrementAndGet();
        ObjectNode out = json.createObjectNode().put("display_id", "FLT26-0001");
        if (bookBreak) {
            out.put("status", "In-Progress").put("book_break", true);
            out.putObject("book_break_details").put("itinerary_id", "itin-1").put("alert", "Fare increased by INR 1,023");
        } else if (poll > purchasePollsBeforeConfirmed) {
            bookingStatus.put(id, "Confirmed");
            out.put("status", "success").put("info", "Ticket Booked Successfully!").put("book_break", false);
            out.putObject("DEL_BOM").put("status", "Confirmed");
            out.putArray("itineraries").add("DEL_BOM");
        } else {
            out.put("status", "In-Progress").put("book_break", false);
            out.putObject("DEL_BOM").put("status", "Ticketing-Initiated");
            out.putArray("itineraries").add("DEL_BOM");
        }
        reply(ex, 200, out);
    }

    private void ticketStatus(HttpExchange ex, JsonNode body) throws IOException {
        String id = body.path("booking_id").asString();
        ObjectNode out = json.createObjectNode().put("status", "success").put("booking_id", id).put("display_id", "FLT26-0001");
        out.putObject("booking_details").putObject("DEL_BOM").put("status", bookingStatus.getOrDefault(id, "Unknown"))
                .put("airline_pnr", "C4N9QY").put("gds_pnr", "").put("itinerary_id", "itin-1");
        out.putArray("pax_details").addObject().put("id", "pax-1").put("type", "adults");
        reply(ex, 201, out);
    }

    private void reply(HttpExchange ex, int status, JsonNode body) throws IOException {
        byte[] bytes = json.writeValueAsBytes(body);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
