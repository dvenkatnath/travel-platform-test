package com.travelplatform.connector.elkanio;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.ConnectorDescriptor;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.SupplierException.Kind;
import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareBreakdown;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Itinerary;
import com.travelplatform.model.Money;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.SupplierId;
import com.travelplatform.model.Traveller;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * ELKANIO's consolidated flight API behind the platform's {@link SupplierConnector} contract.
 *
 * <ul>
 *   <li><b>Search:</b> {@code flight-search} opens a 15-minute session, then {@code flight-search-data}
 *       is polled until complete or until the gateway's deadline, whichever is first.</li>
 *   <li><b>Re-price:</b> {@code fare-details} lists the fares of the chosen flight; the cheapest is
 *       priced with {@code air-pricing}.</li>
 *   <li><b>Book:</b> {@code create-booking}, then {@code purchase} paid from the ELKANIO wallet, then
 *       {@code purchase-status} until confirmed, then {@code ticket-status} for the airline PNR.</li>
 *   <li><b>Cancel:</b> {@code cancel-ticket} for every confirmed itinerary of the booking.</li>
 * </ul>
 *
 * One way journeys only, like the mock suppliers: a round trip is two searches. Prices are in INR.
 */
public final class ElkanioConnector implements SupplierConnector {

    public static final SupplierId ID = new SupplierId("elkanio");

    private static final Logger log = LoggerFactory.getLogger(ElkanioConnector.class);

    private static final DateTimeFormatter TRAVEL_DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter DOB = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'00:00:00.000'Z'");
    private static final Duration SESSION_LIFE = Duration.ofMinutes(15);
    /** Stop polling search results this long before the gateway's deadline and answer with what we have. */
    private static final Duration SEARCH_MARGIN = Duration.ofMillis(400);
    private static final Pattern KG = Pattern.compile("(\\d+)\\s*(?:kg|KG|Kg)");
    private static final ZoneOffset INDIA = ZoneOffset.ofHoursMinutes(5, 30);
    private static final String REF_PREFIX = "elk1|";

    private final ConnectorDescriptor descriptor =
            new ConnectorDescriptor(ID, "ELKANIO", "elkanio-api-v1", Set.of(FareType.PUBLISHED));
    private final ElkanioSettings settings;
    private final ElkanioHttp http;

    /** Offers from recent searches, so re-price and book can rebuild the journey. Dropped once expired. */
    private final Map<String, FareOffer> searched = new ConcurrentHashMap<>();
    /** The fare chosen and priced for an offer, needed to book it. */
    private final Map<String, PricedFare> priced = new ConcurrentHashMap<>();
    /** Bookings by idempotency key, so a retry resumes instead of booking twice. */
    private final Map<String, BookingState> bookings = new ConcurrentHashMap<>();

    public ElkanioConnector(ElkanioSettings settings, HttpClient http, Clock clock) {
        this.settings = settings;
        this.http = new ElkanioHttp(ID, settings, http, clock);
    }

    public ElkanioConnector(ElkanioSettings settings) {
        this(settings, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), Clock.systemUTC());
    }

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    // ---------------------------------------------------------------------------------- search

    @Override
    public List<FareOffer> searchFlights(FlightSearchRequest request, SupplierCall call) {
        forgetExpired();
        ObjectNode body = http.object()
                .put("journey_type", "One Way")
                .put("cabin_class", cabin(request.cabin()))
                .put("fare_type", settings.fareType())
                .put("is_direct_flight", false)
                .put("combinational", false);
        body.putArray("journey_details").addObject()
                .put("source_city", request.origin().value())
                .put("destination_city", request.destination().value())
                .put("travel_date", request.departureDate().format(TRAVEL_DATE));
        body.putObject("passenger_details")
                .put("adults", request.passengers().adults())
                .put("children", request.passengers().children())
                .put("infants", request.passengers().infants());
        body.putArray("preffered_airline");

        JsonNode started = http.post("/flights/flight-search", body, call.deadline());
        String session = started.path("session_id").asString("");
        if (session.isBlank() || !"success".equalsIgnoreCase(started.path("status").asString(""))) {
            throw http.fail(Kind.INVALID_RESPONSE, "Search not started: " + info(started));
        }
        Instant expiresAt = sessionExpiry(started);

        Instant stopAt = call.deadline().minus(SEARCH_MARGIN);
        List<FareOffer> offers = List.of();
        while (true) {
            JsonNode data = http.post("/flights/flight-search-data", http.object().put("session_id", session), call.deadline());
            if (data.path("response_meta_data").path("session_break").asBoolean(false)) {
                throw http.fail(Kind.UNAVAILABLE, "Search session ended: " + info(data.path("response_meta_data")));
            }
            JsonNode results = data.path("flight_search_response");
            offers = offers(request, session, results, expiresAt);
            if (results.path("search_metadata").path("is_complete").asBoolean(false)) {
                break;
            }
            if (!http.now().isBefore(stopAt)) {
                log.info("ELKANIO search {} still running at the deadline; answering with {} offers", session, offers.size());
                break;
            }
            http.pause(stopAt);
        }
        offers.forEach(o -> searched.put(o.offerId(), o));
        return offers;
    }

    private List<FareOffer> offers(FlightSearchRequest request, String session, JsonNode results, Instant expiresAt) {
        List<FareOffer> offers = new ArrayList<>();
        for (Map.Entry<String, JsonNode> entry : results.properties()) {
            if (!entry.getValue().isArray()) {
                continue; // "itineraries" is the only other array, and it holds strings
            }
            for (JsonNode option : entry.getValue()) {
                if (!option.isObject()) continue;
                try {
                    offers.add(offer(request, session, entry.getKey(), option, expiresAt));
                } catch (RuntimeException e) {
                    // One odd flight must not cost the customer the whole supplier.
                    log.debug("Skipping an ELKANIO option on {}: {}", entry.getKey(), e.getMessage());
                }
            }
        }
        offers.sort(Comparator.comparing(o -> o.price().netTotal()));
        return offers;
    }

    private FareOffer offer(FlightSearchRequest request, String session, String itineraryKey, JsonNode option, Instant expiresAt) {
        String segmentId = option.path("segmentID").asString("");
        if (segmentId.isBlank()) throw new IllegalArgumentException("no segmentID");
        String currency = option.path("currency").asString("INR");
        if (!"INR".equalsIgnoreCase(currency)) throw new IllegalArgumentException("not INR: " + currency);

        List<FlightSegment> segments = new ArrayList<>();
        int seatsLeft = Integer.MAX_VALUE;
        for (Map.Entry<String, JsonNode> leg : option.path("flightSegments").properties()) {
            for (JsonNode s : leg.getValue()) {
                segments.add(segment(s));
                if (s.has("seatsRemaining")) seatsLeft = Math.min(seatsLeft, s.path("seatsRemaining").asInt(9));
            }
        }
        Money total = inr(option.path("offerFare").asDouble(option.path("publishFare").asDouble(-1)));
        if (total.isNegative()) throw new IllegalArgumentException("no fare");
        Money taxes = inr(Math.min(option.path("Tax").asDouble(0), total.amount().doubleValue()));
        FareBreakdown price = new FareBreakdown(total.minus(taxes), taxes, Money.inr(0));

        String offerId = REF_PREFIX + session + "|" + itineraryKey + "|" + segmentId;
        return new FareOffer(ID, offerId, new Itinerary(segments), request.cabin(), FareType.PUBLISHED,
                "Standard", price, option.path("isRefundable").asBoolean(false),
                checkedBaggage(option.path("default_baggage")), seatsLeft == Integer.MAX_VALUE ? -1 : seatsLeft, expiresAt);
    }

    private static FlightSegment segment(JsonNode s) {
        JsonNode dep = s.path("departure");
        JsonNode arr = s.path("arrival");
        OffsetDateTime departure = localTime(dep.path("departureDatetime").asString(""), dep.path("countryCode").asString(""));
        OffsetDateTime arrival = localTime(arr.path("arrivalDatetime").asString(""), arr.path("countryCode").asString(""));
        int minutes = s.path("durationInMinutes").asInt(0);
        if (!arrival.isAfter(departure) && minutes > 0) {
            // Time zones outside India are not known here; trust the flying time instead.
            arrival = departure.plusMinutes(minutes);
        }
        return new FlightSegment(s.path("airlineCode").asString("").strip().toUpperCase(Locale.ROOT),
                s.path("flightNumber").asString("").strip().toUpperCase(Locale.ROOT),
                AirportCode.of(dep.path("airportCode").asString("")), AirportCode.of(arr.path("airportCode").asString("")),
                departure, arrival);
    }

    /** ELKANIO sends local airport times without an offset; Indian airports are +05:30. */
    private static OffsetDateTime localTime(String value, String countryCode) {
        try {
            LocalDateTime local = LocalDateTime.parse(value.strip());
            return local.atOffset("IN".equalsIgnoreCase(countryCode) || countryCode.isBlank() ? INDIA : ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("bad time " + value, e);
        }
    }

    private static int checkedBaggage(JsonNode baggage) {
        for (Map.Entry<String, JsonNode> leg : baggage.properties()) {
            Matcher m = KG.matcher(leg.getValue().path("checkInBag").asString(""));
            if (m.find()) return Integer.parseInt(m.group(1));
        }
        return 0;
    }

    // --------------------------------------------------------------------------------- reprice

    @Override
    public Optional<FareOffer> reprice(String offerId, FlightSearchRequest originalRequest, SupplierCall call) {
        Ref ref = Ref.parse(offerId);
        FareOffer original = searched.get(offerId);
        if (ref == null || original == null || original.isExpired(http.now())) {
            return Optional.empty(); // unknown or older than the ELKANIO session: search again
        }
        JsonNode details = http.post("/flights/fare-details",
                http.object().put("session_id", ref.session).put("segment_id", ref.segmentId), call.deadline());
        if (details.path("response_meta_data").path("session_break").asBoolean(false)) {
            return Optional.empty();
        }
        JsonNode cheapest = null;
        for (JsonNode fare : details.path("fareDetails")) {
            if (fare.path("fare_id").asString("").isBlank()) continue;
            if (cheapest == null || fare.path("offeredFare").asDouble() < cheapest.path("offeredFare").asDouble()) {
                cheapest = fare;
            }
        }
        if (cheapest == null) {
            return Optional.empty();
        }
        String fareId = cheapest.path("fare_id").asString();
        ObjectNode body = http.object().put("session_id", ref.session);
        body.putArray("segments").addObject().put("segment_id", ref.segmentId).put("fare_id", fareId);
        JsonNode pricing = http.post("/flights/air-pricing", body, call.deadline());
        if (pricing.path("response_meta_data").path("session_break").asBoolean(false)
                || !"success".equalsIgnoreCase(pricing.path("status").asString(""))) {
            return Optional.empty();
        }
        JsonNode fares = pricing.path("flight_air_pricing").path("fareDetails");
        JsonNode fare = fares.path(ref.itineraryKey);
        if (fare.isMissingNode()) {
            fare = fares.properties().stream().map(Map.Entry::getValue).findFirst().orElse(null);
        }
        if (fare == null || !fare.has("offeredFare")) {
            throw http.fail(Kind.INVALID_RESPONSE, "Pricing answer without a fare");
        }
        Money total = inr(fare.path("offeredFare").asDouble());
        double taxSum = 0;
        for (JsonNode part : fare.path("fareBreakdown")) taxSum += part.path("tax").asDouble(0);
        Money taxes = inr(Math.min(taxSum, total.amount().doubleValue()));
        String family = firstNonBlank(fare.path("supplier_fareType").asString(""), fare.path("fareType").asString(""), "Standard");
        int baggage = checkedBaggage(fare.path("default_baggage"));

        priced.put(offerId, new PricedFare(fareId, total));
        Instant expiresAt = original.expiresAt();
        return Optional.of(new FareOffer(ID, offerId, original.itinerary(), original.cabin(), FareType.PUBLISHED, family,
                new FareBreakdown(total.minus(taxes), taxes, Money.inr(0)), fare.path("isRefundable").asBoolean(original.refundable()),
                baggage > 0 ? baggage : original.checkedBaggageKg(), original.seatsLeft(), expiresAt));
    }

    // ------------------------------------------------------------------------------------ book

    @Override
    public SupplierBooking book(BookingRequest request, SupplierCall call) {
        BookingState state = bookings.computeIfAbsent(request.idempotencyKey(), k -> new BookingState());
        synchronized (state) {
            if (state.result != null) {
                return state.result;
            }
            Ref ref = Ref.parse(request.offerId());
            if (ref == null) {
                return state.finish(SupplierBooking.rejected("This fare is no longer available"));
            }
            if (state.bookingId == null) {
                PricedFare fare = priced.get(request.offerId());
                if (fare == null) {
                    if (reprice(request.offerId(), request.search(), call).isEmpty()) {
                        return state.finish(SupplierBooking.rejected("This fare is no longer available"));
                    }
                    fare = priced.get(request.offerId());
                }
                JsonNode created = http.post("/flights/create-booking", bookingBody(ref, fare, request), call.deadline());
                String bookingId = created.path("booking_id").asString("");
                if (!created.path("status").asBoolean(false) || bookingId.isBlank()) {
                    return state.finish(SupplierBooking.rejected("The airline did not accept the booking: "
                            + info(created.path("response_meta_data"))));
                }
                state.bookingId = bookingId;
                state.session = ref.session;
                state.fare = fare;
            }
            if (!state.purchased) {
                ObjectNode purchase = http.object()
                        .put("session_id", state.session)
                        .put("booking_id", state.bookingId)
                        .put("amount", state.fare.total.amount().toPlainString())
                        .put("payment_mode", settings.paymentMode());
                JsonNode paid = http.post("/flights/purchase", purchase, call.deadline());
                if (!paid.path("status").asBoolean(false)) {
                    return state.finish(SupplierBooking.rejected("Ticketing was refused: " + info(paid.path("response_meta_data"))));
                }
                state.purchased = true;
            }
            return awaitTicket(state, call);
        }
    }

    private SupplierBooking awaitTicket(BookingState state, SupplierCall call) {
        ObjectNode ask = http.object().put("session_id", state.session).put("booking_id", state.bookingId);
        while (true) {
            JsonNode status = http.post("/flights/purchase-status", ask, call.deadline());
            if (status.path("book_break").asBoolean(false)) {
                // The airline changed price or schedule mid-booking: decline rather than charge a different fare.
                JsonNode details = status.path("book_break_details");
                ObjectNode decline = http.object()
                        .put("session_id", state.session)
                        .put("booking_id", state.bookingId)
                        .put("itinerary_id", details.path("itinerary_id").asString(""))
                        .put("book_break", true)
                        .put("book_proceed", false);
                http.post("/flights/purchase", decline, call.deadline());
                return state.finish(SupplierBooking.rejected("The airline changed this flight while booking: "
                        + firstNonBlank(details.path("alert").asString(""), "", "price or schedule changed")));
            }
            String overall = status.path("status").asString("").toLowerCase(Locale.ROOT);
            if (overall.startsWith("fail") || overall.equals("rejected") || overall.equals("cancelled")) {
                return state.finish(SupplierBooking.rejected("The airline could not ticket: " + info(status)));
            }
            if (overall.equals("success") && allItinerariesConfirmed(status)) {
                JsonNode ticket = http.post("/flights/ticket-status", http.object().put("booking_id", state.bookingId), call.deadline());
                String pnr = pnr(ticket, status);
                return state.finish(SupplierBooking.confirmed(pnr, state.bookingId, state.fare.total));
            }
            if (!http.now().isBefore(call.deadline())) {
                // Keep the state: the saga retries with the same key and we carry on polling.
                throw http.fail(Kind.TIMEOUT, "Ticketing still in progress for ELKANIO booking " + state.bookingId);
            }
            http.pause(call.deadline());
        }
    }

    private static boolean allItinerariesConfirmed(JsonNode status) {
        JsonNode itineraries = status.path("itineraries");
        if (!itineraries.isArray() || itineraries.isEmpty()) return true;
        for (JsonNode key : itineraries) {
            String s = status.path(key.asString("")).path("status").asString("");
            if (!"confirmed".equalsIgnoreCase(s)) return false;
        }
        return true;
    }

    private static String pnr(JsonNode ticket, JsonNode status) {
        for (Map.Entry<String, JsonNode> it : ticket.path("booking_details").properties()) {
            String pnr = firstNonBlank(it.getValue().path("airline_pnr").asString(""), it.getValue().path("gds_pnr").asString(""), "");
            if (!pnr.isBlank()) return pnr;
        }
        return firstNonBlank(ticket.path("display_id").asString(""), status.path("display_id").asString(""), "PENDING");
    }

    private ObjectNode bookingBody(Ref ref, PricedFare fare, BookingRequest request) {
        ObjectNode body = http.object().put("session_id", ref.session);
        body.putArray("segments").addObject().put("segment_id", ref.segmentId).put("fare_id", fare.fareId);
        body.putArray("itineraries").add(ref.itineraryKey);
        ArrayNode pax = body.putArray("pax_details");
        for (Traveller t : request.travellers()) {
            ObjectNode p = pax.addObject()
                    .put("type", switch (t.type()) {
                        case ADULT -> "adults";
                        case CHILD -> "child";
                        case INFANT -> "infant";
                    })
                    .put("title", title(t))
                    .put("firstName", t.firstName())
                    .put("lastName", t.lastName())
                    .put("gender", male(t) ? "Male" : "Female")
                    .put("nationality", settings.nationality());
            if (t.dateOfBirth() != null) {
                p.put("dob", t.dateOfBirth().format(DOB));
            }
        }
        Contact contact = request.contact();
        String digits = contact.phone().replaceAll("[^0-9]", "");
        String code = "+91";
        if (contact.phone().strip().startsWith("+") && digits.length() > 10) {
            code = "+" + digits.substring(0, digits.length() - 10);
            digits = digits.substring(digits.length() - 10);
        }
        body.putObject("contact").put("phoneCode", code).put("phone", digits).put("email", contact.email());
        body.putObject("gstDetails");
        return body;
    }

    /** ELKANIO wants Mr / Mrs / Ms for adults and Master / Miss for children and infants. */
    static String title(Traveller t) {
        String given = t.title().replace(".", "").strip().toLowerCase(Locale.ROOT);
        boolean male = male(t);
        if (t.type() != PaxType.ADULT) {
            return male ? "Master" : "Miss";
        }
        return switch (given) {
            case "mrs" -> "Mrs";
            case "ms", "miss" -> "Ms";
            default -> male ? "Mr" : "Ms";
        };
    }

    private static boolean male(Traveller t) {
        String given = t.title().replace(".", "").strip().toLowerCase(Locale.ROOT);
        return given.isEmpty() || given.equals("mr") || given.equals("master") || given.equals("mstr");
    }

    // ---------------------------------------------------------------------------------- cancel

    @Override
    public void cancel(String supplierRef, SupplierCall call) {
        JsonNode ticket = http.post("/flights/ticket-status", http.object().put("booking_id", supplierRef), call.deadline());
        List<String> paxIds = new ArrayList<>();
        for (JsonNode p : ticket.path("pax_details")) {
            String id = p.path("id").asString("");
            if (!id.isBlank()) paxIds.add(id);
        }
        for (Map.Entry<String, JsonNode> it : ticket.path("booking_details").properties()) {
            JsonNode details = it.getValue();
            String itineraryId = details.path("itinerary_id").asString("");
            if (!"confirmed".equalsIgnoreCase(details.path("status").asString("")) || itineraryId.isBlank() || paxIds.isEmpty()) {
                continue; // nothing ticketed here, or already cancelled
            }
            ObjectNode body = http.object()
                    .put("booking_id", supplierRef)
                    .put("itinerary_id", itineraryId)
                    .put("remarks", "Cancelled by the travel platform: the booking could not be completed");
            ArrayNode ids = body.putArray("pax_ids");
            paxIds.forEach(ids::add);
            JsonNode answer = http.post("/flights/cancel-ticket", body, call.deadline());
            if (!"success".equalsIgnoreCase(answer.path("status").asString(""))) {
                throw http.fail(Kind.UNAVAILABLE, "Cancel not accepted for " + it.getKey() + ": " + info(answer));
            }
        }
    }

    // --------------------------------------------------------------------------------- helpers

    private Instant sessionExpiry(JsonNode started) {
        Instant fallback = http.now().plus(SESSION_LIFE);
        long epoch = started.path("sessionExpiresAt").asLong(0);
        if (epoch <= 0) return fallback;
        Instant at = Instant.ofEpochSecond(epoch);
        return at.isAfter(http.now()) && at.isBefore(fallback.plus(Duration.ofMinutes(1))) ? at : fallback;
    }

    private void forgetExpired() {
        Instant now = http.now();
        searched.entrySet().removeIf(e -> e.getValue().isExpired(now));
        priced.keySet().retainAll(searched.keySet());
    }

    private static Money inr(double amount) {
        return new Money(BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP), Money.INR);
    }

    private static String cabin(CabinClass cabin) {
        return switch (cabin) {
            case ECONOMY -> "Economy";
            case PREMIUM_ECONOMY -> "Premium Economy";
            case BUSINESS -> "Business Class";
            case FIRST -> "First Class";
        };
    }

    private static String info(JsonNode node) {
        String info = node.path("info").asString("");
        if (!info.isBlank()) return info;
        String error = node.path("errors").path("description").asString("");
        return error.isBlank() ? "no reason given" : error;
    }

    private static String firstNonBlank(String a, String b, String c) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return c;
    }

    /** What an offer id carries: the ELKANIO session, the itinerary key and the flight's segment id. */
    private record Ref(String session, String itineraryKey, String segmentId) {
        static Ref parse(String offerId) {
            if (offerId == null || !offerId.startsWith(REF_PREFIX)) return null;
            String[] parts = offerId.substring(REF_PREFIX.length()).split("\\|", 3);
            return parts.length == 3 && !parts[0].isBlank() && !parts[2].isBlank() ? new Ref(parts[0], parts[1], parts[2]) : null;
        }
    }

    private record PricedFare(String fareId, Money total) {}

    private static final class BookingState {
        String bookingId;
        String session;
        PricedFare fare;
        boolean purchased;
        SupplierBooking result;

        SupplierBooking finish(SupplierBooking outcome) {
            result = outcome;
            return outcome;
        }
    }
}
