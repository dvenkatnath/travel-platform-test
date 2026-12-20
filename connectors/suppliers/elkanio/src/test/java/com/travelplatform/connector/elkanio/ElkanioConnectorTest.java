package com.travelplatform.connector.elkanio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ElkanioConnectorTest {

    private final FakeElkanio elkanio;
    private final ElkanioConnector connector;
    private final LocalDate date = LocalDate.now().plusDays(30);
    private final FlightSearchRequest oneAdult = FlightSearchRequest.oneWay("DEL", "BOM", date, new PassengerMix(1, 0, 0));

    ElkanioConnectorTest() throws IOException {
        elkanio = new FakeElkanio();
        connector = connector(FakeElkanio.REFRESH);
    }

    private ElkanioConnector connector(String refresh) {
        return new ElkanioConnector(new ElkanioSettings(elkanio.baseUri(), refresh, null, null, Duration.ofMillis(20), null),
                HttpClient.newHttpClient(), Clock.systemUTC());
    }

    private static SupplierCall call(Duration budget) {
        return new SupplierCall("test", Map.of(), Instant.now().plus(budget), "t-" + System.nanoTime());
    }

    private BookingRequest booking(FareOffer offer, String key) {
        return new BookingRequest(offer.offerId(), oneAdult,
                List.of(new Traveller(PaxType.ADULT, "Ms", "Asha", "Rao", null)),
                new Contact("asha@example.com", "+91 98765 43210"), key);
    }

    @AfterEach
    void stop() {
        elkanio.close();
    }

    @Test
    void sendsTheSearchInElkaniosShapeAndMapsTheResults() {
        List<FareOffer> offers = connector.searchFlights(oneAdult, call(Duration.ofSeconds(3)));

        var search = elkanio.callsTo("/flights/flight-search").getFirst().body();
        assertThat(search.path("journey_type").asString()).isEqualTo("One Way");
        assertThat(search.path("journey_details").path(0).path("travel_date").asString())
                .isEqualTo(String.format("%02d-%02d-%d", date.getDayOfMonth(), date.getMonthValue(), date.getYear()));
        assertThat(search.path("cabin_class").asString()).isEqualTo("Economy");
        assertThat(search.path("fare_type").asString()).isEqualTo("Regular");
        assertThat(search.path("passenger_details").path("adults").asInt()).isEqualTo(1);

        // Three good options; the one with a malformed flight number is skipped.
        assertThat(offers).hasSize(3);
        FareOffer indigo = offers.stream().filter(o -> o.itinerary().segments().getFirst().carrierCode().equals("6E")).findFirst().orElseThrow();
        assertThat(indigo.price().netTotal().amount()).isEqualByComparingTo(new BigDecimal("4821.50"));
        assertThat(indigo.price().taxes().amount()).isEqualByComparingTo(new BigDecimal("921.50"));
        assertThat(indigo.checkedBaggageKg()).isEqualTo(15);
        assertThat(indigo.seatsLeft()).isEqualTo(7);
        assertThat(indigo.itinerary().segments().getFirst().departure())
                .isEqualTo(OffsetDateTime.of(date.atTime(7, 15), ZoneOffset.ofHoursMinutes(5, 30)));
        FareOffer via = offers.stream().filter(o -> o.itinerary().segments().size() == 2).findFirst().orElseThrow();
        assertThat(via.itinerary().segments().get(1).destination().toString()).contains("BOM");
    }

    @Test
    void refreshesTheAccessTokenOnceAndAgainWhenElkanioRejectsIt() {
        connector.searchFlights(oneAdult, call(Duration.ofSeconds(3)));
        assertThat(elkanio.tokenRefreshes.get()).isEqualTo(1);
        assertThat(elkanio.callsTo("/flights/flight-search").getFirst().authorization()).isEqualTo("Bearer access-1");

        elkanio.currentAccess = "access-2"; // ELKANIO revoked the old one
        connector.searchFlights(oneAdult, call(Duration.ofSeconds(3)));
        assertThat(elkanio.tokenRefreshes.get()).isEqualTo(2);
    }

    @Test
    void explainsAnIpThatElkanioHasNotAllowed() {
        elkanio.rejectIp = true;
        assertThatThrownBy(() -> connector.searchFlights(oneAdult, call(Duration.ofSeconds(3))))
                .isInstanceOf(SupplierException.class)
                .hasMessageContaining("IP")
                .satisfies(e -> assertThat(((SupplierException) e).kind()).isEqualTo(SupplierException.Kind.UNAVAILABLE));
    }

    @Test
    void explainsABadRefreshToken() {
        assertThatThrownBy(() -> connector("wrong").searchFlights(oneAdult, call(Duration.ofSeconds(3))))
                .isInstanceOf(SupplierException.class)
                .hasMessageContaining("refresh token");
    }

    @Test
    void returnsWhatItHasWhenTheBudgetRunsOut() {
        elkanio.searchPollsBeforeComplete = 1_000;
        Instant start = Instant.now();
        List<FareOffer> offers = connector.searchFlights(oneAdult, call(Duration.ofMillis(1500)));
        assertThat(Duration.between(start, Instant.now())).isLessThan(Duration.ofMillis(1500));
        assertThat(offers).hasSize(1);
    }

    @Test
    void reportsABrokenSearchSessionAsUnavailable() {
        elkanio.breakSearchSession = true;
        assertThatThrownBy(() -> connector.searchFlights(oneAdult, call(Duration.ofSeconds(3))))
                .isInstanceOf(SupplierException.class)
                .satisfies(e -> assertThat(((SupplierException) e).kind()).isEqualTo(SupplierException.Kind.UNAVAILABLE));
    }

    @Test
    void repricesAtTheCheapestFareOfTheFlight() {
        FareOffer offer = connector.searchFlights(oneAdult, call(Duration.ofSeconds(3))).getFirst();
        FareOffer repriced = connector.reprice(offer.offerId(), oneAdult, call(Duration.ofSeconds(5))).orElseThrow();
        assertThat(elkanio.callsTo("/flights/air-pricing").getFirst().body().path("segments").path(0).path("fare_id").asString())
                .isEqualTo("FARE-saver");
        assertThat(repriced.price().netTotal().amount()).isEqualByComparingTo(new BigDecimal("4890"));
        assertThat(repriced.price().taxes().amount()).isEqualByComparingTo(new BigDecimal("990"));
        assertThat(repriced.fareFamily()).isEqualTo("Saver");
    }

    @Test
    void booksPaysAndReturnsTheAirlinePnrSendingTravellersInElkaniosShape() {
        FareOffer offer = connector.searchFlights(oneAdult, call(Duration.ofSeconds(3))).getFirst();
        connector.reprice(offer.offerId(), oneAdult, call(Duration.ofSeconds(5)));
        SupplierBooking booked = connector.book(booking(offer, "k-1"), call(Duration.ofSeconds(10)));

        assertThat(booked.isConfirmed()).isTrue();
        assertThat(booked.pnr()).isEqualTo("C4N9QY");
        var create = elkanio.callsTo("/flights/create-booking").getFirst().body();
        var pax = create.path("pax_details").path(0);
        assertThat(pax.path("type").asString()).isEqualTo("adults");
        assertThat(pax.path("title").asString()).isEqualTo("Ms");
        assertThat(pax.path("gender").asString()).isEqualTo("Female");
        assertThat(create.path("contact").path("phoneCode").asString()).isEqualTo("+91");
        assertThat(create.path("contact").path("phone").asString()).isEqualTo("9876543210");
        assertThat(elkanio.callsTo("/flights/purchase").getFirst().body().path("payment_mode").asString()).isEqualTo("Wallet");

        // Same key again: no second booking at ELKANIO.
        SupplierBooking again = connector.book(booking(offer, "k-1"), call(Duration.ofSeconds(10)));
        assertThat(again.supplierRef()).isEqualTo(booked.supplierRef());
        assertThat(elkanio.bookingsCreated.get()).isEqualTo(1);

        connector.cancel(booked.supplierRef(), call(Duration.ofSeconds(10)));
        var cancel = elkanio.callsTo("/flights/cancel-ticket").getFirst().body();
        assertThat(cancel.path("itinerary_id").asString()).isEqualTo("itin-1");
        assertThat(cancel.path("pax_ids").path(0).asString()).isEqualTo("pax-1");
        connector.cancel(booked.supplierRef(), call(Duration.ofSeconds(10)));
        assertThat(elkanio.callsTo("/flights/cancel-ticket")).hasSize(1);
    }

    @Test
    void declinesAFareChangeAtTicketingAndRejectsTheBooking() {
        elkanio.bookBreak = true;
        FareOffer offer = connector.searchFlights(oneAdult, call(Duration.ofSeconds(3))).getFirst();
        connector.reprice(offer.offerId(), oneAdult, call(Duration.ofSeconds(5)));
        SupplierBooking booked = connector.book(booking(offer, "k-2"), call(Duration.ofSeconds(10)));

        assertThat(booked.isConfirmed()).isFalse();
        var decline = elkanio.callsTo("/flights/purchase").getLast().body();
        assertThat(decline.path("book_break").asBoolean()).isTrue();
        assertThat(decline.path("book_proceed").asBoolean()).isFalse();
    }
}
