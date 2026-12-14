package com.travelplatform.transaction.booking;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.mock.MockSupplierConnector;
import com.travelplatform.connector.mock.MockSupplierProfile;
import com.travelplatform.loyalty.LoyaltyException;
import com.travelplatform.loyalty.PointsHold;
import com.travelplatform.loyalty.mock.DemoLoyaltyProgrammes;
import com.travelplatform.loyalty.mock.MockLms;
import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Money;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import com.travelplatform.payments.AuthorizeRequest;
import com.travelplatform.payments.Authorization;
import com.travelplatform.payments.PaymentMethod;
import com.travelplatform.payments.mock.MockPaymentGateway;
import com.travelplatform.transaction.booking.clients.Clients;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The saga's neighbours, backed by the real mock supplier, mock LMS and mock payment gateway
 * instead of HTTP, so the saga's behaviour is tested end to end in one process.
 */
@TestConfiguration(proxyBeanMethods = false)
public class FakeServices {

    public static final MockSupplierConnector SUPPLIER = new MockSupplierConnector(
            MockSupplierProfile.airhub().withLatency(Duration.ZERO, Duration.ZERO));
    public static final Map<String, MockLms> LMS = new ConcurrentHashMap<>();
    public static final Map<String, MockPaymentGateway> PSP = new ConcurrentHashMap<>();
    /** The latest payment per bank, to check what happened to it. */
    public static final Map<String, Authorization> LAST_PAYMENT = new ConcurrentHashMap<>();
    /** Sell price per offerRef, as the SRP would quote it. Tests set it. */
    public static final Map<String, BigDecimal> QUOTES = new ConcurrentHashMap<>();

    /** Supplier reference per ticketing idempotency key, to check what was cancelled. */
    public static final Map<String, String> TICKETS = new ConcurrentHashMap<>();
    /** Offer ids the airline refuses to ticket on a return leg. Tests set it. */
    public static final java.util.Set<String> REFUSE_RETURN = ConcurrentHashMap.newKeySet();

    /**
     * Travellers whose surname starts with this get a slow airline: the booking is pending at
     * first and settles on the second status check. "SlowFail" settles as a refusal.
     */
    public static final String SLOW_AIRLINE_SURNAME = "Slow";
    static final Map<String, int[]> PENDING_CHECKS = new ConcurrentHashMap<>();
    static final Map<String, String> PENDING_PNR = new ConcurrentHashMap<>();
    static final java.util.Set<String> AIRLINE_FAILS_LATER = ConcurrentHashMap.newKeySet();

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static MockLms lms(String tenant) {
        return LMS.computeIfAbsent(tenant, DemoLoyaltyProgrammes::forTenant);
    }

    public static MockPaymentGateway psp(String tenant) {
        return PSP.computeIfAbsent(tenant, t -> new MockPaymentGateway());
    }

    static FlightSearchRequest search(JsonNode s) {
        return new FlightSearchRequest(AirportCode.of(s.path("origin").asString()), AirportCode.of(s.path("destination").asString()),
                LocalDate.parse(s.path("departureDate").asString()), Optional.empty(),
                new PassengerMix(s.path("adults").asInt(1), s.path("children").asInt(0), s.path("infants").asInt(0)), CabinClass.ECONOMY);
    }

    /** The first offer the mock supplier sells for a search, as an offerRef the fake SRP understands. */
    public static String offerRef(LocalDate date, BigDecimal sell) {
        return offerRef("DEL", "BOM", date, sell);
    }

    public static String offerRef(String origin, String destination, LocalDate date, BigDecimal sell) {
        FareOffer offer = SUPPLIER.searchFlights(FlightSearchRequest.oneWay(origin, destination, date, PassengerMix.adults(1)), call("t")).getFirst();
        String ref = offer.supplierId().value() + "|" + offer.offerId();
        QUOTES.put(ref, sell);
        return ref;
    }

    private static SupplierCall call(String tenant) {
        return new SupplierCall(tenant, Map.of(), Instant.now().plusSeconds(10), "test");
    }

    @Bean
    @Primary
    Clients.Pricing fakePricing() {
        return (tenant, offerRef, searchJson, segment, fareTypes) -> {
            BigDecimal sell = QUOTES.get(offerRef);
            if (sell == null) {
                return Clients.QuoteOutcome.of(Clients.QuoteOutcome.Kind.GONE);
            }
            String[] parts = offerRef.split("\\|", 2);
            return Clients.QuoteOutcome.ok(new Clients.Quote(parts[0], parts[1], "[{\"origin\":\"DEL\",\"destination\":\"BOM\"}]",
                    "Saver", "PUBLISHED", null, sell, sell.subtract(new BigDecimal("300")), new BigDecimal("300")));
        };
    }

    @Bean
    @Primary
    Clients.Supplier fakeSupplier() {
        return new Clients.Supplier() {
            @Override
            public Clients.TicketOutcome book(String tenant, String supplierId, String offerId, String searchJson,
                                              String travellersJson, String contactJson, String key) {
                if (key.endsWith(":ticket-return") && REFUSE_RETURN.contains(offerId)) {
                    return Clients.TicketOutcome.rejected("No seats left on the return flight");
                }
                List<Traveller> travellers = new ArrayList<>();
                for (JsonNode t : JSON.readTree(travellersJson)) {
                    travellers.add(new Traveller(PaxType.valueOf(t.path("type").asString()), t.path("title").asString(""),
                            t.path("firstName").asString(), t.path("lastName").asString(), null));
                }
                JsonNode c = JSON.readTree(contactJson);
                SupplierBooking b = SUPPLIER.book(new BookingRequest(offerId, search(JSON.readTree(searchJson)), travellers,
                        new Contact(c.path("email").asString(), c.path("phone").asString()), key), call(tenant));
                if (b.isConfirmed()) {
                    TICKETS.put(key, b.supplierRef());
                }
                if (b.isConfirmed() && travellers.getFirst().lastName().startsWith(SLOW_AIRLINE_SURNAME)) {
                    // The airline takes the booking but answers later; see status().
                    PENDING_CHECKS.put(b.supplierRef(), new int[] {0});
                    if (travellers.getFirst().lastName().equals("SlowFail")) {
                        AIRLINE_FAILS_LATER.add(b.supplierRef());
                    }
                    PENDING_PNR.put(b.supplierRef(), b.pnr());
                    return Clients.TicketOutcome.pending(b.supplierRef(), "Airline still ticketing");
                }
                return b.isConfirmed()
                        ? Clients.TicketOutcome.confirmed(b.pnr(), b.supplierRef())
                        : Clients.TicketOutcome.rejected(b.reason());
            }

            @Override
            public Clients.TicketOutcome status(String tenant, String supplierId, String supplierRef) {
                int checks = ++PENDING_CHECKS.get(supplierRef)[0];
                if (checks < 2) {
                    return Clients.TicketOutcome.pending(supplierRef, "Airline still ticketing");
                }
                return AIRLINE_FAILS_LATER.contains(supplierRef)
                        ? Clients.TicketOutcome.rejected("The airline could not issue the ticket")
                        : Clients.TicketOutcome.confirmed(PENDING_PNR.get(supplierRef), supplierRef);
            }

            @Override
            public void cancel(String tenant, String supplierId, String supplierRef) {
                SUPPLIER.cancel(supplierRef, call(tenant));
            }
        };
    }

    @Bean
    @Primary
    Clients.Loyalty fakeLoyalty() {
        return new Clients.Loyalty() {
            @Override
            public Clients.HoldOutcome hold(String tenant, String memberId, long points, String key) {
                try {
                    PointsHold hold = lms(tenant).hold(memberId, points, key);
                    return new Clients.HoldOutcome(true, hold.holdId(), lms(tenant).programme().valueOf(points), null);
                } catch (LoyaltyException | IllegalArgumentException e) {
                    return new Clients.HoldOutcome(false, null, null, e.getMessage());
                }
            }

            @Override
            public void commit(String tenant, String holdId) {
                lms(tenant).commit(holdId);
            }

            @Override
            public void release(String tenant, String holdId) {
                lms(tenant).release(holdId);
            }
        };
    }

    @Bean
    @Primary
    Clients.Payments fakePayments() {
        return new Clients.Payments() {
            @Override
            public Clients.PaymentOutcome authorize(String tenant, BigDecimal amount, String type, String token, String key, String ref) {
                Authorization a = psp(tenant).authorize(new AuthorizeRequest(new Money(amount, Money.INR),
                        new PaymentMethod(PaymentMethod.Type.valueOf(type), token), key, ref));
                LAST_PAYMENT.put(tenant, a);
                return new Clients.PaymentOutcome(a.status() == Authorization.Status.AUTHORIZED, a.id(), a.methodLabel(), a.declineReason());
            }

            @Override
            public void capture(String tenant, String paymentId) {
                LAST_PAYMENT.put(tenant, psp(tenant).capture(paymentId));
            }

            @Override
            public void voidPayment(String tenant, String paymentId) {
                LAST_PAYMENT.put(tenant, psp(tenant).voidAuthorization(paymentId));
            }
        };
    }
}
