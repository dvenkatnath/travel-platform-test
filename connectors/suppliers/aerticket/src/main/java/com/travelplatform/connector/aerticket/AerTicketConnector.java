package com.travelplatform.connector.aerticket;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.ConnectorDescriptor;
import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.FareBreakdown;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Itinerary;
import com.travelplatform.model.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * AerTicket flights behind the canonical connector contract.
 *
 * <ul>
 *   <li><b>Search</b> starts one AerTicket search per fare type we sell through it (each opens a
 *       15-minute session) and polls the results until they are complete or our deadline comes,
 *       answering with what has arrived. Search results carry one price per flight; the fare
 *       families behind it are fetched when the customer picks the flight (re-price).</li>
 *   <li><b>Re-price</b> fetches the flight's fares, picks one and calls Get Updated Pricing. If
 *       the session has expired it searches again and finds the same flights.</li>
 *   <li><b>Book</b> prices again in the session, checks AerTicket's booking requirements, creates
 *       the booking, buys it from the AerTicket wallet and polls until the airline answers. If the
 *       airline has not answered by our deadline, the booking is {@code PENDING} and the caller
 *       asks again with {@link #checkBooking}. A fare rise or schedule change during ticketing
 *       is declined, so the customer never pays a price they did not see.</li>
 *   <li><b>Cancel</b> cancels every ticketed passenger (charges first, as AerTicket requires),
 *       releases holds, and refuses while the airline is still ticketing.</li>
 * </ul>
 *
 * Booking is idempotent through the {@link IdempotencyStore}: AerTicket rejects a second booking
 * of the same passenger on the same flight, so a retry must find the first booking instead.
 */
public final class AerTicketConnector implements SupplierConnector {

    private static final Logger log = LoggerFactory.getLogger(AerTicketConnector.class);

    /** Offers expire this long before AerTicket's session does, so a booking never starts in a dying session. */
    private static final Duration SESSION_MARGIN = Duration.ofSeconds(60);
    private static final Duration DEFAULT_SESSION = Duration.ofMinutes(15);
    /** Time kept back from the deadline to map results and answer. */
    private static final Duration RESERVE = Duration.ofMillis(250);
    /** Shown until the customer picks a flight and its fare families are fetched. */
    static final String SEARCH_FARE_FAMILY = "Lowest fare";

    private final AerTicketSettings settings;
    private final AerTicketApi api;
    private final IdempotencyStore store;
    private final Clock clock;
    private final ConnectorDescriptor descriptor;

    public AerTicketConnector(AerTicketSettings settings, IdempotencyStore store) {
        this(settings, store, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), Clock.systemUTC());
    }

    AerTicketConnector(AerTicketSettings settings, IdempotencyStore store, HttpClient http, Clock clock) {
        this.settings = settings;
        this.store = store;
        this.clock = clock;
        this.api = new AerTicketApi(settings, http, JsonMapper.builder().build(), clock);
        this.descriptor = new ConnectorDescriptor(settings.supplierId(), "AerTicket", "aerticket-flights-1", settings.fareTypes().keySet());
    }

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    // ------------------------------------------------------------------ search

    private record Session(String id, Instant expiresAt) {}

    /** Results by AerTicket segment id, and whether AerTicket said the search was complete. */
    private record Results(Map<String, JsonNode> options, boolean complete) {}

    @Override
    public List<FareOffer> searchFlights(FlightSearchRequest request, SupplierCall call) {
        Map<FareType, Future<List<FareOffer>>> searches = new EnumMap<>(FareType.class);
        List<FareOffer> offers = new ArrayList<>();
        SupplierException firstFailure = null;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (FareType fareType : settings.fareTypes().keySet()) {
                searches.put(fareType, executor.submit(() -> searchOneFareType(request, fareType, call)));
            }
            for (Map.Entry<FareType, Future<List<FareOffer>>> search : searches.entrySet()) {
                try {
                    offers.addAll(search.getValue().get());
                } catch (ExecutionException e) {
                    SupplierException failure = e.getCause() instanceof SupplierException se ? se
                            : api.failure(SupplierException.Kind.INVALID_RESPONSE, "Search failed: " + e.getCause(), e.getCause());
                    if (search.getKey() == FareType.PUBLISHED || firstFailure == null) {
                        firstFailure = failure;
                    }
                    log.warn("AerTicket {} search failed for trace {}: {}", search.getKey(), call.traceId(), failure.getMessage());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw api.failure(SupplierException.Kind.TIMEOUT, "Interrupted", e);
                }
            }
        }
        if (offers.isEmpty() && firstFailure != null) {
            throw firstFailure;
        }
        offers.sort(Comparator.comparing(o -> o.price().netTotal()));
        return offers;
    }

    private List<FareOffer> searchOneFareType(FlightSearchRequest request, FareType fareType, SupplierCall call) {
        Session session = startSearch(request, fareType, call);
        Results results = pollResults(session, call);
        if (!results.complete() && results.options().isEmpty()) {
            throw api.failure(SupplierException.Kind.TIMEOUT, "AerTicket had no results yet when our time ran out", null);
        }
        List<FareOffer> offers = new ArrayList<>();
        int skipped = 0;
        for (JsonNode option : results.options().values()) {
            Optional<FareOffer> offer = searchOffer(option, request, fareType, session);
            if (offer.isPresent()) {
                offers.add(offer.get());
            } else {
                skipped++;
            }
        }
        if (skipped > 0) {
            log.info("AerTicket {} search: skipped {} results we could not represent (trace {})", fareType, skipped, call.traceId());
        }
        return offers;
    }

    private Session startSearch(FlightSearchRequest request, FareType fareType, SupplierCall call) {
        ObjectNode body = api.object();
        AerTicketMapper.searchBody(body, request, settings.fareTypes().get(fareType));
        AerTicketApi.Reply reply = api.post("/flights/flight-search", body, call);
        String sessionId = reply.body().path("session_id").asString("");
        if (!reply.ok() || sessionId.isBlank()) {
            throw api.failure(SupplierException.Kind.INVALID_RESPONSE, "AerTicket refused the search: " + reply.info(), null);
        }
        JsonNode expires = reply.body().path("sessionExpiresAt");
        Instant expiresAt = expires.isNumber() ? Instant.ofEpochSecond(expires.asLong()) : clock.instant().plus(DEFAULT_SESSION);
        return new Session(sessionId, expiresAt);
    }

    private Results pollResults(Session session, SupplierCall call) {
        Map<String, JsonNode> options = new LinkedHashMap<>();
        while (true) {
            AerTicketApi.Reply reply = api.post("/flights/flight-search-data", api.object().put("session_id", session.id()), call);
            if (reply.sessionBroken() || !reply.ok()) {
                throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket ended the search: " + reply.info(), null);
            }
            JsonNode response = reply.body().path("flight_search_response");
            for (JsonNode itineraryKey : response.path("itineraries")) {
                for (JsonNode option : response.path(itineraryKey.asString())) {
                    String segmentId = option.path("segmentID").asString("");
                    if (!segmentId.isBlank()) {
                        options.put(segmentId, option);
                    }
                }
            }
            if (response.path("search_metadata").path("is_complete").asBoolean(false)) {
                return new Results(options, true);
            }
            if (!timeForAnotherPoll(call)) {
                return new Results(options, false);
            }
            pause(call);
        }
    }

    private Optional<FareOffer> searchOffer(JsonNode option, FlightSearchRequest request, FareType fareType, Session session) {
        JsonNode legs = AerTicketMapper.tripLegs(option.path("flightSegments"));
        Optional<Itinerary> itinerary = AerTicketMapper.itinerary(legs);
        Optional<FareBreakdown> price = AerTicketMapper.price(AerTicketMapper.decimal(option.path("offerFare")),
                AerTicketMapper.decimal(option.path("Tax")));
        if (itinerary.isEmpty() || price.isEmpty() || !inr(option) || !servesRequest(itinerary.get(), request)) {
            return Optional.empty();
        }
        OfferRef ref = new OfferRef(fareType, session.id(), session.expiresAt(), option.path("segmentID").asString(), null, null,
                AerTicketMapper.designators(itinerary.get()));
        return Optional.of(new FareOffer(settings.supplierId(), ref.encode(), itinerary.get(), request.cabin(), fareType,
                SEARCH_FARE_FAMILY, price.get(), option.path("isRefundable").asBoolean(false),
                AerTicketMapper.checkedBaggageKg(option.path("default_baggage")), AerTicketMapper.seatsLeft(legs),
                session.expiresAt().minus(SESSION_MARGIN)));
    }

    private static boolean inr(JsonNode node) {
        String currency = node.path("currency").asString("INR");
        return currency.isBlank() || "INR".equalsIgnoreCase(currency);
    }

    private static boolean servesRequest(Itinerary itinerary, FlightSearchRequest request) {
        return itinerary.origin().equals(request.origin()) && itinerary.destination().equals(request.destination())
                && itinerary.segments().getFirst().departure().toLocalDate().equals(request.departureDate());
    }

    // ------------------------------------------------------------------ re-price

    /** AerTicket said the session is over; search again. */
    private static final class SessionExpired extends RuntimeException {
        SessionExpired() {
            super(null, null, false, false);
        }
    }

    /** A fare priced in a live session: our offer, its ref, and AerTicket's pricing answer. */
    private record Priced(OfferRef ref, FareOffer offer, String itineraryKey, JsonNode pricing) {}

    @Override
    public Optional<FareOffer> reprice(String offerId, FlightSearchRequest originalRequest, SupplierCall call) {
        return OfferRef.decode(offerId).flatMap(ref -> priced(ref, originalRequest, call)).map(Priced::offer);
    }

    private Optional<Priced> priced(OfferRef ref, FlightSearchRequest request, SupplierCall call) {
        OfferRef current = ref;
        if (!clock.instant().isBefore(ref.sessionExpiresAt().minus(Duration.ofSeconds(20)))) {
            Optional<OfferRef> again = searchAgain(ref, request, call);
            if (again.isEmpty()) {
                return Optional.empty();
            }
            current = again.get();
        }
        try {
            return priceInSession(current, request, call);
        } catch (SessionExpired expired) {
            Optional<OfferRef> again = searchAgain(ref, request, call);
            if (again.isEmpty()) {
                return Optional.empty();
            }
            try {
                return priceInSession(again.get(), request, call);
            } catch (SessionExpired twice) {
                throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket ended a brand new session", null);
            }
        }
    }

    /** Finds the same flights in a new search session. */
    private Optional<OfferRef> searchAgain(OfferRef ref, FlightSearchRequest request, SupplierCall call) {
        Session session = startSearch(request, ref.fareType(), call);
        Results results = pollResults(session, call);
        for (JsonNode option : results.options().values()) {
            Optional<Itinerary> itinerary = AerTicketMapper.itinerary(AerTicketMapper.tripLegs(option.path("flightSegments")));
            if (itinerary.isPresent() && servesRequest(itinerary.get(), request)
                    && AerTicketMapper.designators(itinerary.get()).equals(ref.flights())) {
                return Optional.of(ref.inSession(session.id(), session.expiresAt(), option.path("segmentID").asString()));
            }
        }
        return Optional.empty();
    }

    private Optional<Priced> priceInSession(OfferRef ref, FlightSearchRequest request, SupplierCall call) {
        String fareId = ref.fareId();
        if (fareId == null) {
            Optional<String> chosen = chooseFare(ref, call);
            if (chosen.isEmpty()) {
                return Optional.empty();
            }
            fareId = chosen.get();
        }
        ObjectNode body = api.object().put("session_id", ref.sessionId());
        body.putArray("segments").addObject().put("segment_id", ref.segmentId()).put("fare_id", fareId);
        AerTicketApi.Reply reply = api.post("/flights/air-pricing", body, call);
        if (reply.sessionBroken() && isExpiry(reply)) {
            throw new SessionExpired();
        }
        JsonNode pricing = reply.body().path("flight_air_pricing");
        if (!reply.ok() || pricing.path("itineraries").isEmpty()) {
            return Optional.empty();
        }
        String itineraryKey = pricing.path("itineraries").get(0).asString();
        JsonNode fare = pricing.path("fareDetails").path(itineraryKey);
        JsonNode trip = pricing.path(itineraryKey);
        JsonNode legs = AerTicketMapper.tripLegs(trip.path("flightSegments"));
        Optional<Itinerary> itinerary = AerTicketMapper.itinerary(legs);
        BigDecimal offered = AerTicketMapper.decimal(fare.path("offeredFare"));
        BigDecimal published = AerTicketMapper.decimal(fare.path("publishedFare"));
        Optional<FareBreakdown> price = AerTicketMapper.price(offered,
                AerTicketMapper.taxes(fare.path("fareBreakdown"), published, request.passengers()));
        if (itinerary.isEmpty() || price.isEmpty() || !inr(fare)
                || !AerTicketMapper.designators(itinerary.get()).equals(ref.flights())) {
            return Optional.empty();
        }
        OfferRef priced = ref.withFare(fareId, price.get().netTotal().amount());
        JsonNode baggage = fare.path("default_baggage").isMissingNode() ? trip.path("default_baggage") : fare.path("default_baggage");
        FareOffer offer = new FareOffer(settings.supplierId(), priced.encode(), itinerary.get(), request.cabin(), ref.fareType(),
                fareFamily(fare), price.get(), fare.path("isRefundable").asBoolean(false),
                AerTicketMapper.checkedBaggageKg(baggage), AerTicketMapper.seatsLeft(legs),
                ref.sessionExpiresAt().minus(SESSION_MARGIN));
        return Optional.of(new Priced(priced, offer, itineraryKey, pricing));
    }

    /**
     * Picks the fare to book: the one nearest the price last quoted to the customer if we have
     * one (after a new search, fare ids change), otherwise the cheapest.
     */
    private Optional<String> chooseFare(OfferRef ref, SupplierCall call) {
        ObjectNode body = api.object().put("segment_id", ref.segmentId()).put("session_id", ref.sessionId());
        AerTicketApi.Reply reply = api.post("/flights/fare-details", body, call);
        if (reply.sessionBroken() && isExpiry(reply)) {
            throw new SessionExpired();
        }
        if (!reply.ok()) {
            return Optional.empty();
        }
        JsonNode best = null;
        BigDecimal bestScore = null;
        for (JsonNode fare : reply.body().path("fareDetails")) {
            BigDecimal offered = AerTicketMapper.decimal(fare.path("offeredFare"));
            if (offered == null || fare.path("fare_id").asString("").isBlank()) {
                continue;
            }
            BigDecimal score = ref.expectedAmount() == null ? offered : offered.subtract(ref.expectedAmount()).abs();
            if (bestScore == null || score.compareTo(bestScore) < 0) {
                best = fare;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best).map(f -> f.path("fare_id").asString());
    }

    /**
     * AerTicket sets {@code session_break} on every failed call, including ones that failed for
     * another reason. Only a 403 or an expiry message means the session itself is over.
     */
    private static boolean isExpiry(AerTicketApi.Reply reply) {
        String info = reply.info().toLowerCase(Locale.ROOT);
        return reply.status() == 403 || info.contains("expire") || info.contains("session");
    }

    private static String fareFamily(JsonNode fare) {
        for (String field : new String[] {"supplier_fareType", "fareType"}) {
            String name = fare.path(field).asString("");
            if (!name.isBlank()) {
                return name.strip();
            }
        }
        return "Standard";
    }

    // ------------------------------------------------------------------ book

    @Override
    public SupplierBooking book(BookingRequest request, SupplierCall call) {
        Optional<String> earlier = store.find(settings.supplierId(), request.idempotencyKey());
        if (earlier.isPresent()) {
            return follow(earlier.get(), call, true);
        }
        Optional<OfferRef> ref = OfferRef.decode(request.offerId());
        if (ref.isEmpty()) {
            return SupplierBooking.rejected("This fare is no longer available");
        }
        Optional<Priced> found = priced(ref.get(), request.search(), call);
        if (found.isEmpty()) {
            return SupplierBooking.rejected("This fare is no longer available");
        }
        Priced priced = found.get();
        BigDecimal amount = priced.offer().price().netTotal().amount();
        BigDecimal quoted = ref.get().expectedAmount();
        if (quoted != null && amount.compareTo(quoted) > 0) {
            return SupplierBooking.rejected("The airline raised the price from " + quoted.toPlainString() + " to " + amount.toPlainString());
        }
        Optional<String> missing = BookingRequirements.missing(priced.pricing(), request.travellers());
        if (missing.isPresent()) {
            return SupplierBooking.rejected(missing.get());
        }

        ObjectNode body = api.object().put("session_id", priced.ref().sessionId());
        body.putArray("segments").addObject().put("segment_id", priced.ref().segmentId()).put("fare_id", priced.ref().fareId());
        body.putArray("itineraries").add(priced.itineraryKey());
        AerTicketMapper.paxDetails(body.putArray("pax_details"), request.travellers());
        AerTicketMapper.contact(body.putObject("contact"), request.contact());
        body.putObject("gstDetails");
        AerTicketApi.Reply created = api.post("/flights/create-booking", body, call);
        String bookingId = created.body().path("booking_id").asString("");
        if (!created.ok() || !created.body().path("status").asBoolean(false) || bookingId.isBlank()) {
            if (created.sessionBroken() && isExpiry(created)) {
                // Retried by the caller with the same key; nothing was booked.
                throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket session ended before booking", null);
            }
            return SupplierBooking.rejected(created.info());
        }
        String recorded = store.remember(settings.supplierId(), request.idempotencyKey(), bookingId);
        if (!recorded.equals(bookingId)) {
            // Another attempt with the same key got there first; follow its booking.
            return follow(recorded, call, true);
        }
        Optional<SupplierBooking> refused = purchase(priced.ref().sessionId(), bookingId, amount, call);
        return refused.orElseGet(() -> pollTicketing(priced.ref().sessionId(), bookingId, call));
    }

    @Override
    public SupplierBooking checkBooking(String supplierRef, SupplierCall call) {
        return follow(supplierRef, call, false);
    }

    /** Pays for the booking from the AerTicket wallet. Empty when AerTicket accepted it. */
    private Optional<SupplierBooking> purchase(String sessionId, String bookingId, BigDecimal amount, SupplierCall call) {
        ObjectNode body = api.object()
                .put("session_id", sessionId)
                .put("booking_id", bookingId)
                .put("amount", amount.setScale(2, RoundingMode.HALF_UP).toPlainString())
                .put("payment_mode", "Wallet");
        AerTicketApi.Reply reply = api.post("/flights/purchase", body, call);
        if (reply.ok() && reply.body().path("status").asBoolean(false)) {
            return Optional.empty();
        }
        String info = reply.info();
        String lower = info.toLowerCase(Locale.ROOT);
        if (lower.contains("already received")) {
            return Optional.empty();
        }
        if (lower.contains("insufficient")) {
            // Our float with AerTicket ran out: an operations problem, not the customer's.
            throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket wallet balance is too low", null);
        }
        return Optional.of(SupplierBooking.rejected(info));
    }

    /** Polls Get Purchase Status until the airline answers or our time runs out. */
    private SupplierBooking pollTicketing(String sessionId, String bookingId, SupplierCall call) {
        while (true) {
            AerTicketApi.Reply reply = api.post("/flights/purchase-status",
                    api.object().put("session_id", sessionId).put("booking_id", bookingId), call);
            if (!reply.ok()) {
                // The search session may be gone; Ticket Status only needs the booking id.
                return fromTicketStatus(bookingId, call, false, false);
            }
            JsonNode status = reply.body();
            switch (status.path("status").asString("").toLowerCase(Locale.ROOT)) {
                case "success" -> {
                    return fromTicketStatus(bookingId, call, false, false);
                }
                case "failure" -> {
                    return anySoftFail(status)
                            ? SupplierBooking.pending(bookingId, "The airline is still confirming the ticket")
                            : SupplierBooking.rejected(failureReason(status));
                }
                default -> {
                    if (status.path("book_break").asBoolean(false)) {
                        Optional<SupplierBooking> declined = answerBookBreak(sessionId, bookingId, status.path("book_break_details"), call);
                        if (declined.isPresent()) {
                            return declined.get();
                        }
                    }
                }
            }
            if (!timeForAnotherPoll(call)) {
                return SupplierBooking.pending(bookingId, "The airline is still issuing the ticket");
            }
            pause(call);
        }
    }

    /**
     * The airline changed something while ticketing and AerTicket paused. We carry on only if
     * nothing changed that the customer would care about (same or lower fare, same times and
     * bags); otherwise we stop, because the customer agreed to a price and a schedule.
     */
    private Optional<SupplierBooking> answerBookBreak(String sessionId, String bookingId, JsonNode details, SupplierCall call) {
        BigDecimal extra = AerTicketMapper.decimal(details.path("fare").path("additional_amount"));
        boolean canProceed = details.path("isBookProceed").asBoolean(false);
        boolean timeChanged = details.path("is_time_changed").asBoolean(false);
        boolean bagsChanged = details.path("baggage").path("is_baggage_changed").asBoolean(false);
        boolean alert = !AerTicketMapper.isBlank(details.path("alert").asString(""));
        boolean dearer = extra != null && extra.signum() > 0 || details.path("is_price_changed").asBoolean(false) && extra == null;
        boolean accept = canProceed && !timeChanged && !bagsChanged && !alert && !dearer;
        String itineraryId = details.path("itinerary_id").asString("");
        if (canProceed && !itineraryId.isBlank()) {
            ObjectNode body = api.object()
                    .put("session_id", sessionId)
                    .put("booking_id", bookingId)
                    .put("itinerary_id", itineraryId)
                    .put("book_break", true)
                    .put("book_proceed", accept);
            api.post("/flights/purchase", body, call);
        }
        if (accept) {
            return Optional.empty();
        }
        String what = dearer ? "fare" : timeChanged ? "flight times" : bagsChanged ? "baggage allowance" : "booking conditions";
        return Optional.of(SupplierBooking.rejected("The airline changed the " + what + " while issuing the ticket, so we stopped"));
    }

    private static boolean anySoftFail(JsonNode status) {
        if (status.path("is_soft_fail").asBoolean(false)) {
            return true;
        }
        for (JsonNode key : status.path("itineraries")) {
            if (status.path(key.asString()).path("is_soft_fail").asBoolean(false)) {
                return true;
            }
        }
        return false;
    }

    private static String failureReason(JsonNode status) {
        String info = status.path("info").asString("");
        return info.isBlank() ? "The airline could not issue the ticket" : info;
    }

    /**
     * Works out a booking's state from Ticket Status, which needs only the booking id and so
     * works after the search session is gone.
     *
     * @param mayPurchase  buy it if it was created but never bought (an earlier attempt died in between)
     * @param mayPoll      keep polling while the airline is working on it
     */
    private SupplierBooking fromTicketStatus(String bookingId, SupplierCall call, boolean mayPurchase, boolean mayPoll) {
        JsonNode status = ticketStatus(bookingId, call);
        JsonNode details = status.path("booking_details");
        boolean allConfirmed = !details.isEmpty();
        boolean allEnquiry = !details.isEmpty();
        boolean bookBreak = false;
        for (Map.Entry<String, JsonNode> itinerary : details.properties()) {
            JsonNode d = itinerary.getValue();
            String s = d.path("status").asString("");
            switch (s) {
                case "Confirmed" -> allEnquiry = false;
                case "Enquiry" -> allConfirmed = false;
                case "Rejected", "Ticket-Released", "Hold-Released", "Hold-Unavailable" -> {
                    return SupplierBooking.rejected(reason(d, "The airline could not issue the ticket"));
                }
                case "Ticketing-Failed", "Hold-Failed" -> {
                    if (!d.path("is_soft_fail").asBoolean(false)) {
                        return SupplierBooking.rejected(reason(d, "The airline could not issue the ticket"));
                    }
                    allConfirmed = false;
                    allEnquiry = false;
                }
                default -> {
                    allConfirmed = false;
                    allEnquiry = false;
                }
            }
            bookBreak |= d.path("is_book_break").asBoolean(false);
        }
        if (allConfirmed) {
            Optional<String> pnr = Optional.empty();
            for (Map.Entry<String, JsonNode> itinerary : details.properties()) {
                pnr = pnr.or(() -> AerTicketMapper.pnr(itinerary.getValue()));
            }
            return pnr.map(p -> SupplierBooking.confirmed(p, bookingId, new Money(netCharged(status), Money.INR)))
                    .orElseGet(() -> SupplierBooking.pending(bookingId, "Ticketed; waiting for the airline's PNR"));
        }
        String sessionId = status.path("session_id").asString("");
        if (allEnquiry) {
            if (!mayPurchase || sessionId.isBlank()) {
                return SupplierBooking.pending(bookingId, "Booking created; payment to AerTicket not confirmed yet");
            }
            Optional<SupplierBooking> refused = purchase(sessionId, bookingId, netCharged(status), call);
            return refused.orElseGet(() -> pollTicketing(sessionId, bookingId, call));
        }
        if ((mayPoll || mayPurchase || bookBreak) && !sessionId.isBlank()) {
            return pollTicketing(sessionId, bookingId, call);
        }
        return SupplierBooking.pending(bookingId, "The airline is still issuing the ticket");
    }

    /** Re-entry from a retry or a status check: follow the booking from where it is. */
    private SupplierBooking follow(String bookingId, SupplierCall call, boolean mayPurchase) {
        return fromTicketStatus(bookingId, call, mayPurchase, true);
    }

    private JsonNode ticketStatus(String bookingId, SupplierCall call) {
        AerTicketApi.Reply reply = api.post("/flights/ticket-status", api.object().put("booking_id", bookingId), call);
        if (!reply.ok() || "failure".equalsIgnoreCase(reply.body().path("status").asString(""))) {
            throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket could not show booking " + bookingId + ": " + reply.info(), null);
        }
        return reply.body();
    }

    /** What AerTicket charges us: the offered fare plus any extras, across itineraries. */
    private static BigDecimal netCharged(JsonNode ticketStatus) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, JsonNode> itinerary : ticketStatus.path("fareDetails").properties()) {
            JsonNode f = itinerary.getValue();
            for (String field : new String[] {"offeredFare", "seats_price", "meals_price", "baggage_price", "special_service_price"}) {
                BigDecimal amount = AerTicketMapper.decimal(f.path(field));
                if (amount != null) {
                    total = total.add(amount);
                }
            }
        }
        return total;
    }

    private static String reason(JsonNode itineraryDetails, String fallback) {
        String error = itineraryDetails.path("error").asString("");
        return AerTicketMapper.isBlank(error) ? fallback : error;
    }

    // ------------------------------------------------------------------ cancel

    @Override
    public void cancel(String supplierRef, SupplierCall call) {
        AerTicketApi.Reply reply = api.post("/flights/ticket-status", api.object().put("booking_id", supplierRef), call);
        if (reply.status() == 400 || reply.status() == 404) {
            return; // nothing booked under this reference
        }
        if (!reply.ok()) {
            throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket could not show booking " + supplierRef + ": " + reply.info(), null);
        }
        JsonNode status = reply.body();
        for (Map.Entry<String, JsonNode> itinerary : status.path("booking_details").properties()) {
            JsonNode d = itinerary.getValue();
            String itineraryId = d.path("itinerary_id").asString("");
            switch (d.path("status").asString("")) {
                case "Confirmed" -> cancelTickets(supplierRef, itineraryId, d.path("cancel_available").asBoolean(false), status, call);
                case "On-Hold" -> {
                    ObjectNode body = api.object().put("booking_id", supplierRef).put("itinerary_key", itinerary.getKey());
                    requireSuccess(api.post("/flights/release-hold", body, call), "release the hold");
                }
                case "Ticketing-Initiated", "Hold-Initiated" -> throw stillTicketing(supplierRef);
                case "Ticketing-Failed", "Hold-Failed" -> {
                    if (d.path("is_soft_fail").asBoolean(false)) {
                        throw stillTicketing(supplierRef);
                    }
                }
                default -> {
                    // Never ticketed, already released or cancelled: nothing to undo.
                }
            }
        }
    }

    private void cancelTickets(String bookingId, String itineraryId, boolean online, JsonNode status, SupplierCall call) {
        List<String> paxIds = paxStillTicketed(status, itineraryId);
        if (paxIds.isEmpty()) {
            return; // cancellation already requested for everyone; AerTicket forbids asking twice
        }
        if (!online) {
            ObjectNode body = api.object().put("itinerary_id", itineraryId);
            paxIds.forEach(body.putArray("pax_ids")::add);
            requireSuccess(api.post("/flights/request-offline-cancellation", body, call), "request an offline cancellation");
            return;
        }
        ObjectNode charges = api.object().put("booking_id", bookingId).put("itinerary_id", itineraryId);
        paxIds.forEach(charges.putArray("pax_ids")::add);
        requireSuccess(api.post("/flights/cancellation-charges", charges, call), "get cancellation charges");
        ObjectNode cancel = api.object().put("booking_id", bookingId).put("itinerary_id", itineraryId)
                .put("remarks", "Booking could not be completed for the customer");
        paxIds.forEach(cancel.putArray("pax_ids")::add);
        requireSuccess(api.post("/flights/cancel-ticket", cancel, call), "cancel the ticket");
    }

    private static List<String> paxStillTicketed(JsonNode status, String itineraryId) {
        List<String> ids = new ArrayList<>();
        for (JsonNode pax : status.path("pax_details")) {
            boolean requested = false;
            for (JsonNode ticket : pax.path("TicketDetails")) {
                if (itineraryId.equals(ticket.path("itinerary_id").asString(""))
                        && !ticket.path("cancellation_id").asString("").isBlank()) {
                    requested = true;
                }
            }
            String id = pax.path("id").asString("");
            if (!requested && !id.isBlank()) {
                ids.add(id);
            }
        }
        return ids;
    }

    private void requireSuccess(AerTicketApi.Reply reply, String action) {
        JsonNode status = reply.body().path("status");
        boolean ok = reply.ok() && (status.isBoolean() ? status.asBoolean() : "success".equalsIgnoreCase(status.asString("")));
        if (!ok) {
            throw api.failure(SupplierException.Kind.UNAVAILABLE, "AerTicket could not " + action + ": " + reply.info(), null);
        }
    }

    private SupplierException stillTicketing(String bookingId) {
        return api.failure(SupplierException.Kind.UNAVAILABLE,
                "Booking " + bookingId + " is still being ticketed by the airline; cancel it once it settles", null);
    }

    // ------------------------------------------------------------------ polling

    private boolean timeForAnotherPoll(SupplierCall call) {
        return clock.instant().plus(settings.pollInterval()).plus(RESERVE).isBefore(call.deadline());
    }

    private void pause(SupplierCall call) {
        try {
            Thread.sleep(settings.pollInterval());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw api.failure(SupplierException.Kind.TIMEOUT, "Interrupted while waiting for AerTicket", e);
        }
    }
}
