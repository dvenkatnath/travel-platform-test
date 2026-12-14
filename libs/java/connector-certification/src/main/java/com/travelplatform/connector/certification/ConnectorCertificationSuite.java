package com.travelplatform.connector.certification;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import java.util.ArrayList;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Certification tests for a supplier connector. Extend this in the connector's test sources and
 * provide the connector (pointed at the supplier's sandbox or a recorded fixture) and a route the
 * supplier is known to serve.
 *
 * <pre>
 * class TripJackCertificationTest extends ConnectorCertificationSuite {
 *     protected SupplierConnector connector() { return new TripJackConnector(sandboxConfig()); }
 * }
 * </pre>
 */
public abstract class ConnectorCertificationSuite {

    /** The connector under test. Called once per test. */
    protected abstract SupplierConnector connector();

    /** A one-way search the supplier is known to return flights for. */
    protected FlightSearchRequest servedRoute() {
        return FlightSearchRequest.oneWay("DEL", "BOM", LocalDate.now().plusDays(30), new PassengerMix(2, 1, 0));
    }

    /** Credentials for the sandbox, if the supplier needs any. */
    protected Map<String, String> credentials() {
        return Map.of();
    }

    /** How long a search may take. Matches the gateway's default per-supplier budget. */
    protected Duration searchBudget() {
        return Duration.ofSeconds(3);
    }

    protected final SupplierCall call() {
        return new SupplierCall("certification", credentials(), Instant.now().plus(searchBudget()), "cert-" + System.nanoTime());
    }

    @Test
    void describesItself() {
        SupplierConnector connector = connector();
        assertThat(connector.descriptor().displayName()).isNotBlank();
        assertThat(connector.descriptor().version()).isNotBlank();
    }

    @Test
    void returnsOffersForAServedRoute() {
        assertThat(search()).isNotEmpty();
    }

    @Test
    void offersMatchTheRequestAndTheSupplier() {
        FlightSearchRequest request = servedRoute();
        for (FareOffer offer : connector().searchFlights(request, call())) {
            assertThat(offer.supplierId()).as("supplier id").isEqualTo(connector().id());
            assertThat(offer.itinerary().origin()).as("origin of %s", offer.offerId()).isEqualTo(request.origin());
            assertThat(offer.itinerary().destination()).as("destination of %s", offer.offerId()).isEqualTo(request.destination());
            assertThat(offer.itinerary().segments().getFirst().departure().toLocalDate())
                    .as("departure date of %s", offer.offerId()).isEqualTo(request.departureDate());
            assertThat(offer.cabin()).isEqualTo(request.cabin());
        }
    }

    @Test
    void offersArePricedSensiblyAndNotAlreadyExpired() {
        Instant now = Instant.now();
        for (FareOffer offer : search()) {
            assertThat(offer.price().netTotal().amount()).as("total of %s", offer.offerId()).isPositive();
            assertThat(offer.price().netTotal().currency().getCurrencyCode()).isEqualTo("INR");
            assertThat(offer.isExpired(now)).as("%s already expired", offer.offerId()).isFalse();
        }
    }

    @Test
    void onlySellsFareTypesItDeclares() {
        Set<FareType> declared = connector().descriptor().fareTypes();
        assertThat(search()).allSatisfy(offer -> assertThat(declared).contains(offer.fareType()));
    }

    @Test
    void offerIdsAreUnique() {
        List<FareOffer> offers = search();
        Set<String> ids = offers.stream().map(FareOffer::offerId).collect(Collectors.toSet());
        assertThat(ids).hasSize(offers.size());
    }

    @Test
    void answersWithinTheBudget() {
        long start = System.nanoTime();
        search();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(searchBudget());
    }

    @Test
    void repricesAnOfferItReturned() {
        FlightSearchRequest request = servedRoute();
        FareOffer offer = connector().searchFlights(request, call()).getFirst();
        Optional<FareOffer> repriced = connector().reprice(offer.offerId(), request, call());
        assertThat(repriced).isPresent();
        assertThat(repriced.get().itinerary().journeyKey()).isEqualTo(offer.itinerary().journeyKey());
    }

    @Test
    void repricingAnUnknownOfferReturnsEmpty() {
        assertThat(connector().reprice("no-such-offer", servedRoute(), call())).isEmpty();
    }

    @Test
    void booksAnOfferOnceForTheSameIdempotencyKey() {
        SupplierConnector connector = connector();
        FlightSearchRequest request = servedRoute();
        FareOffer offer = connector.searchFlights(request, call()).getFirst();
        BookingRequest booking = bookingFor(offer, request, "cert-" + System.nanoTime());
        SupplierBooking first = connector.book(booking, call());
        assertThat(first.isConfirmed()).as("booking of %s: %s", offer.offerId(), first.reason()).isTrue();
        assertThat(first.pnr()).isNotBlank();
        assertThat(connector.book(booking, call())).as("retry with the same key").isEqualTo(first);
        connector.cancel(first.supplierRef(), call());
        connector.cancel(first.supplierRef(), call());
    }

    @Test
    void rejectsBookingAnUnknownOffer() {
        FlightSearchRequest request = servedRoute();
        FareOffer offer = connector().searchFlights(request, call()).getFirst();
        BookingRequest booking = bookingFor(offer, request, "cert-" + System.nanoTime());
        BookingRequest unknown = new BookingRequest("no-such-offer", request, booking.travellers(), booking.contact(), booking.idempotencyKey());
        assertThat(connector().book(unknown, call()).isConfirmed()).isFalse();
    }

    /** Sandbox-safe travellers for the served route's passenger mix. */
    protected BookingRequest bookingFor(FareOffer offer, FlightSearchRequest request, String key) {
        List<Traveller> travellers = new ArrayList<>();
        PassengerMix pax = request.passengers();
        // Titles that imply a gender, and a nationality: real airlines require both on Indian routes.
        for (int i = 0; i < pax.adults(); i++) {
            travellers.add(new Traveller(PaxType.ADULT, "Ms", "Test", "Adult" + (char) ('a' + i), null, null, "IN"));
        }
        for (int i = 0; i < pax.children(); i++) {
            travellers.add(new Traveller(PaxType.CHILD, "Mstr", "Test", "Child" + (char) ('a' + i),
                    request.departureDate().minusYears(8), null, "IN"));
        }
        for (int i = 0; i < pax.infants(); i++) {
            travellers.add(new Traveller(PaxType.INFANT, "Miss", "Test", "Infant" + (char) ('a' + i),
                    request.departureDate().minusMonths(10), null, "IN"));
        }
        return new BookingRequest(offer.offerId(), request, travellers, new Contact("sandbox@example.com", "+91 90000 00000"), key);
    }

    private List<FareOffer> search() {
        return connector().searchFlights(servedRoute(), call());
    }
}
