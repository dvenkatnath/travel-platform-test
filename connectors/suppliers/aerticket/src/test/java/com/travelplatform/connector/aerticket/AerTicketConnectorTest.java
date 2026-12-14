package com.travelplatform.connector.aerticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Gender;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class AerTicketConnectorTest {

    private static final FlightSearchRequest DEL_BOM =
            FlightSearchRequest.oneWay("DEL", "BOM", LocalDate.now().plusDays(20), new PassengerMix(1, 0, 0));

    private AerTicketStandIn standIn;
    private IdempotencyStore store;
    private AerTicketConnector connector;

    @BeforeEach
    void start() throws IOException {
        standIn = new AerTicketStandIn();
        store = IdempotencyStore.inMemory();
        connector = newConnector();
    }

    @AfterEach
    void stop() {
        standIn.close();
    }

    private AerTicketConnector newConnector() {
        return new AerTicketConnector(AerTicketCertificationTest.settings(standIn), store, HttpClient.newHttpClient(), Clock.systemUTC());
    }

    private static SupplierCall call(Duration budget) {
        return new SupplierCall("aurora", Map.of(), Instant.now().plus(budget), "test-" + UUID.randomUUID());
    }

    private static SupplierCall call() {
        return call(Duration.ofSeconds(5));
    }

    private static Traveller adult(String lastName) {
        return new Traveller(PaxType.ADULT, "Ms", "Asha", lastName, null, null, "IN");
    }

    private static BookingRequest booking(String offerId, Traveller traveller) {
        return new BookingRequest(offerId, DEL_BOM, List.of(traveller), new Contact("asha@example.com", "+91 98200 12345"),
                "bk-" + UUID.randomUUID());
    }

    /** Search, then re-price the cheapest published offer, as the booking flow does. */
    private FareOffer quoted() {
        FareOffer cheapest = connector.searchFlights(DEL_BOM, call()).stream()
                .filter(o -> o.fareType() == FareType.PUBLISHED).findFirst().orElseThrow();
        return connector.reprice(cheapest.offerId(), DEL_BOM, call()).orElseThrow();
    }

    // ------------------------------------------------------------------ search and price

    @Test
    void searchesEachFareTypeAndPollsUntilComplete() {
        List<FareOffer> offers = connector.searchFlights(DEL_BOM, call());

        assertThat(offers).hasSize(6); // 3 flights x (published + student)
        assertThat(offers).extracting(FareOffer::fareType).containsOnly(FareType.PUBLISHED, FareType.STUDENT);
        assertThat(offers).allSatisfy(o -> {
            assertThat(o.price().netTotal().amount()).isPositive();
            assertThat(o.offerId().length()).as("fits our offer id column").isLessThan(200);
        });
        FareOffer connection = offers.stream().filter(o -> o.itinerary().stops() == 1).findFirst().orElseThrow();
        assertThat(connection.itinerary().segments()).extracting(s -> s.carrierCode() + s.flightNumber()).containsExactly("6E512", "6E77");
        assertThat(connection.itinerary().segments().getFirst().departure().getOffset().toString()).isEqualTo("+05:30");
        assertThat(standIn.count("/flights/flight-search-data")).isGreaterThanOrEqualTo(4);
    }

    @Test
    void answersWithPartialResultsWhenTheSearchIsNotDoneInTime() {
        standIn.pollsUntilComplete = 1_000;

        List<FareOffer> offers = connector.searchFlights(DEL_BOM, call(Duration.ofMillis(600)));

        assertThat(offers).isNotEmpty().hasSizeLessThan(6);
    }

    @Test
    void repricingFetchesTheRealFareFamily() {
        FareOffer offer = quoted();

        assertThat(offer.fareFamily()).isEqualTo("Saver");
        assertThat(offer.price().taxes().amount()).isEqualByComparingTo("700");
        assertThat(offer.price().netTotal().amount()).isEqualByComparingTo("4600");
    }

    @Test
    void repricingAfterTheSessionExpiredSearchesAgainForTheSameFlights() {
        FareOffer offer = quoted();
        standIn.expireSessions();

        FareOffer again = connector.reprice(offer.offerId(), DEL_BOM, call()).orElseThrow();

        assertThat(again.itinerary().journeyKey()).isEqualTo(offer.itinerary().journeyKey());
        assertThat(again.offerId()).isNotEqualTo(offer.offerId());
        assertThat(standIn.count("/flights/flight-search")).isEqualTo(3); // two fare types, then one again
    }

    @Test
    void offerRefsSurviveARoundTrip() {
        OfferRef ref = new OfferRef(FareType.STUDENT, UUID.randomUUID().toString(), Instant.ofEpochSecond(1_830_000_900L),
                "VEN-" + UUID.randomUUID() + "_$_SEG-" + UUID.randomUUID(), "FARE-" + UUID.randomUUID(), new BigDecimal("4911.50"),
                List.of("6E512", "6E77"));

        assertThat(OfferRef.decode(ref.encode())).contains(ref);
        assertThat(OfferRef.decode("no-such-offer")).isEmpty();
        OfferRef odd = new OfferRef(FareType.PUBLISHED, "abc", Instant.ofEpochSecond(1L), "SEG~1", null, null, List.of("AI805"));
        assertThat(OfferRef.decode(odd.encode())).contains(odd);
    }

    // ------------------------------------------------------------------ book

    @Test
    void booksAndTicketsWithTheWallet() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Rao")), call());

        assertThat(result.isConfirmed()).as(result.reason()).isTrue();
        assertThat(result.pnr()).hasSize(6);
        assertThat(result.netCharged().amount()).isEqualByComparingTo("4600");
        JsonNode purchase = standIn.purchaseBodies.getFirst();
        assertThat(purchase.path("payment_mode").asString()).isEqualTo("Wallet");
        assertThat(purchase.path("amount").asString()).isEqualTo("4600.00");
    }

    @Test
    void aRetryWithTheSameKeyNeverBooksTwice() {
        FareOffer offer = quoted();
        BookingRequest request = booking(offer.offerId(), adult("Rao"));

        SupplierBooking first = connector.book(request, call());
        SupplierBooking again = newConnector().book(request, call()); // another gateway instance, same store

        assertThat(again).isEqualTo(first);
        assertThat(standIn.count("/flights/create-booking")).isEqualTo(1);
        assertThat(standIn.count("/flights/purchase")).isEqualTo(1);
    }

    @Test
    void aRetryAfterAnAttemptDiedBeforePayingPaysForTheSameBooking() {
        FareOffer offer = quoted();
        BookingRequest request = booking(offer.offerId(), adult("Rao"));
        standIn.walletBalance = BigDecimal.ZERO;
        assertThatThrownBy(() -> connector.book(request, call()))
                .isInstanceOfSatisfying(SupplierException.class, e -> assertThat(e.kind()).isEqualTo(SupplierException.Kind.UNAVAILABLE))
                .hasMessageContaining("wallet");

        standIn.walletBalance = new BigDecimal("100000");
        SupplierBooking retried = connector.book(request, call());

        assertThat(retried.isConfirmed()).as(retried.reason()).isTrue();
        assertThat(standIn.count("/flights/create-booking")).isEqualTo(1);
    }

    @Test
    void aSlowAirlineLeavesTheBookingPendingUntilItAnswers() {
        standIn.slowPolls = 1_000;
        FareOffer offer = quoted();

        SupplierBooking pending = connector.book(booking(offer.offerId(), adult("Slow")), call(Duration.ofSeconds(1)));

        assertThat(pending.isPending()).isTrue();
        assertThat(pending.supplierRef()).isNotBlank();
        assertThat(connector.checkBooking(pending.supplierRef(), call(Duration.ofMillis(400))).isPending()).isTrue();

        standIn.settle(pending.supplierRef(), true);
        SupplierBooking settled = connector.checkBooking(pending.supplierRef(), call());
        assertThat(settled.isConfirmed()).isTrue();
        assertThat(settled.pnr()).isNotBlank();
    }

    @Test
    void aSoftFailureIsPendingNotRejected() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Softfail")), call());

        assertThat(result.isPending()).isTrue();
        standIn.settle(result.supplierRef(), false);
        assertThat(connector.checkBooking(result.supplierRef(), call()).status()).isEqualTo(SupplierBooking.Status.REJECTED);
    }

    @Test
    void aHardFailureIsRejected() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Soldout")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
    }

    @Test
    void aFareRiseDuringTicketingIsDeclined() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Fareup")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
        assertThat(result.reason()).contains("fare");
        assertThat(standIn.purchaseBodies.getLast().path("book_proceed").asBoolean(true)).isFalse();
    }

    @Test
    void aScheduleChangeDuringTicketingIsDeclined() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Timechange")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
        assertThat(result.reason()).contains("flight times");
    }

    @Test
    void aFareDropDuringTicketingIsAccepted() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Faredown")), call());

        assertThat(result.isConfirmed()).as(result.reason()).isTrue();
        assertThat(standIn.purchaseBodies.getLast().path("book_proceed").asBoolean(false)).isTrue();
    }

    @Test
    void aPriceRiseSinceTheQuoteIsRejectedBeforeBooking() {
        FareOffer offer = quoted();
        standIn.priceDrift = new BigDecimal("350");

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Rao")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
        assertThat(result.reason()).contains("raised the price");
        assertThat(standIn.count("/flights/create-booking")).isZero();
    }

    @Test
    void requirementsWeCannotMeetAreRejectedBeforeBooking() {
        FareOffer offer = quoted();
        standIn.validations.put("isAdtPPN", true);

        SupplierBooking result = connector.book(booking(offer.offerId(), adult("Rao")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
        assertThat(result.reason()).contains("passport");
        assertThat(standIn.count("/flights/create-booking")).isZero();
    }

    @Test
    void nationalityAndGenderAreRequiredWhenTheAirlineAsks() {
        FareOffer offer = quoted();

        SupplierBooking noNationality = connector.book(booking(offer.offerId(),
                new Traveller(PaxType.ADULT, "Ms", "Asha", "Rao", null)), call());
        SupplierBooking noGender = connector.book(booking(offer.offerId(),
                new Traveller(PaxType.ADULT, "Dr", "Asha", "Rao", null, null, "IN")), call());
        SupplierBooking doctorWithGender = connector.book(booking(offer.offerId(),
                new Traveller(PaxType.ADULT, "Dr", "Asha", "Rao", null, Gender.FEMALE, "IN")), call());

        assertThat(noNationality.reason()).contains("nationality");
        assertThat(noGender.reason()).contains("gender");
        assertThat(doctorWithGender.isConfirmed()).as(doctorWithGender.reason()).isTrue();
    }

    @Test
    void foreignNationalsNeedPassportDetailsWeCannotCollectYet() {
        FareOffer offer = quoted();

        SupplierBooking result = connector.book(booking(offer.offerId(),
                new Traveller(PaxType.ADULT, "Mr", "John", "Smith", null, null, "GB")), call());

        assertThat(result.status()).isEqualTo(SupplierBooking.Status.REJECTED);
        assertThat(result.reason()).contains("not Indian nationals");
    }

    // ------------------------------------------------------------------ cancel

    @Test
    void cancelsATicketOnceAndCanBeAskedAgain() {
        FareOffer offer = quoted();
        SupplierBooking booked = connector.book(booking(offer.offerId(), adult("Rao")), call());

        connector.cancel(booked.supplierRef(), call());
        connector.cancel(booked.supplierRef(), call());

        assertThat(standIn.count("/flights/cancellation-charges")).isEqualTo(1);
        assertThat(standIn.count("/flights/cancel-ticket")).isEqualTo(1);
        assertThat(standIn.booking(booked.supplierRef()).cancellationIds).hasSize(1);
    }

    @Test
    void refusesToCancelWhileTheAirlineIsStillTicketing() {
        standIn.slowPolls = 1_000;
        FareOffer offer = quoted();
        SupplierBooking pending = connector.book(booking(offer.offerId(), adult("Slow")), call(Duration.ofMillis(800)));

        assertThatThrownBy(() -> connector.cancel(pending.supplierRef(), call()))
                .isInstanceOf(SupplierException.class).hasMessageContaining("still being ticketed");
    }

    // ------------------------------------------------------------------ auth

    @Test
    void getsANewAccessTokenWhenAerTicketRejectsTheOldOne() {
        connector.searchFlights(DEL_BOM, call());
        standIn.revokeAccessTokens();

        assertThat(connector.searchFlights(DEL_BOM, call())).isNotEmpty();
        assertThat(standIn.count("/auth/token/refresh")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void aBadRefreshTokenMakesTheSupplierUnavailable() {
        AerTicketSettings base = AerTicketCertificationTest.settings(standIn);
        AerTicketConnector wrong = new AerTicketConnector(new AerTicketSettings(base.supplierId(), base.baseUrl(), "wrong",
                base.fareTypes(), base.pollInterval()), store, HttpClient.newHttpClient(), Clock.systemUTC());

        assertThatThrownBy(() -> wrong.searchFlights(DEL_BOM, call()))
                .isInstanceOfSatisfying(SupplierException.class, e -> assertThat(e.kind()).isEqualTo(SupplierException.Kind.UNAVAILABLE));
    }

    @Test
    void usesTheBanksOwnTokenWhenItHasOne() {
        AerTicketSettings base = AerTicketCertificationTest.settings(standIn);
        AerTicketConnector noDefault = new AerTicketConnector(new AerTicketSettings(base.supplierId(), base.baseUrl(), null,
                base.fareTypes(), base.pollInterval()), store, HttpClient.newHttpClient(), Clock.systemUTC());
        SupplierCall bankCall = new SupplierCall("aurora", Map.of(AerTicketSettings.REFRESH_TOKEN, AerTicketStandIn.REFRESH_TOKEN),
                Instant.now().plusSeconds(5), "t");

        assertThat(noDefault.searchFlights(DEL_BOM, bankCall)).isNotEmpty();
    }
}
