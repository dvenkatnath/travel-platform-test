package com.travelplatform.connector.mock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** The mock market must create the situations the SRP layer is built for. */
class MockMarketTest {

    private final FlightSearchRequest request =
            FlightSearchRequest.oneWay("DEL", "BOM", LocalDate.of(2027, 1, 15), PassengerMix.adults(1));

    private List<FareOffer> search(MockSupplierProfile profile) {
        return new MockSupplierConnector(profile.withLatency(Duration.ZERO, Duration.ZERO).withFailureRate(0))
                .searchFlights(request, new SupplierCall("aurora", Map.of(), Instant.now().plusSeconds(3), "t"));
    }

    @Test
    void theSameFlightIsSoldBySeveralSuppliersAtDifferentPrices() {
        Set<String> skyline = journeys(search(MockSupplierProfile.skyline()));
        Set<String> airhub = journeys(search(MockSupplierProfile.airhub()));
        skyline.retainAll(airhub);
        assertThat(skyline).isNotEmpty();
    }

    @Test
    void scheduleIsDeterministic() {
        assertThat(journeys(search(MockSupplierProfile.airhub()))).isEqualTo(journeys(search(MockSupplierProfile.airhub())));
    }

    @Test
    void specialFaresComeOnlyFromSuppliersThatHaveThem() {
        assertThat(search(MockSupplierProfile.airhub())).anyMatch(o -> o.fareType() == FareType.STUDENT);
        assertThat(search(MockSupplierProfile.skyline())).allMatch(o -> o.fareType() == FareType.PUBLISHED);
    }

    @Test
    void anUnreliableSupplierFails() {
        MockSupplierConnector alwaysDown = new MockSupplierConnector(
                MockSupplierProfile.farebox().withLatency(Duration.ZERO, Duration.ZERO).withFailureRate(0.999));
        assertThatThrownBy(() -> alwaysDown.searchFlights(request,
                new SupplierCall("aurora", Map.of(), Instant.now().plusSeconds(3), "t")))
                .isInstanceOf(SupplierException.class);
    }

    @Test
    void aSlowSupplierTimesOutAtTheDeadline() {
        MockSupplierConnector slow = new MockSupplierConnector(
                MockSupplierProfile.skyline().withLatency(Duration.ofSeconds(5), Duration.ofSeconds(5)));
        assertThatThrownBy(() -> slow.searchFlights(request,
                new SupplierCall("aurora", Map.of(), Instant.now().plusMillis(100), "t")))
                .isInstanceOfSatisfying(SupplierException.class,
                        e -> assertThat(e.kind()).isEqualTo(SupplierException.Kind.TIMEOUT));
    }

    private static Set<String> journeys(List<FareOffer> offers) {
        return offers.stream().map(o -> o.itinerary().journeyKey()).collect(Collectors.toSet());
    }
}
