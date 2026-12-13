package com.travelplatform.model;

import static com.travelplatform.model.TestFlights.segment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ItineraryTest {

    private final FlightSegment delBom = segment("AI", "865", "DEL", "BOM", "2027-01-10T06:00", "2027-01-10T08:15");
    private final FlightSegment bomGoi = segment("AI", "663", "BOM", "GOI", "2027-01-10T10:00", "2027-01-10T11:10");

    @Test
    void connectingItineraryReportsStopsAndDuration() {
        Itinerary itinerary = new Itinerary(List.of(delBom, bomGoi));
        assertThat(itinerary.stops()).isEqualTo(1);
        assertThat(itinerary.origin()).isEqualTo(AirportCode.of("DEL"));
        assertThat(itinerary.destination()).isEqualTo(AirportCode.of("GOI"));
        assertThat(itinerary.totalDuration()).isEqualTo(Duration.ofMinutes(310));
    }

    @Test
    void sameFlightsFromDifferentSuppliersShareAJourneyKey() {
        Itinerary fromSupplierA = new Itinerary(List.of(delBom, bomGoi));
        Itinerary fromSupplierB = new Itinerary(List.of(
                segment("AI", "865", "DEL", "BOM", "2027-01-10T06:00", "2027-01-10T08:15"),
                segment("AI", "663", "BOM", "GOI", "2027-01-10T10:00", "2027-01-10T11:10")));
        assertThat(fromSupplierA.journeyKey()).isEqualTo(fromSupplierB.journeyKey())
                .isEqualTo("AI865@DEL2027-01-10>AI663@BOM2027-01-10");
    }

    @Test
    void rejectsDisconnectedSegments() {
        FlightSegment blrGoi = segment("6E", "511", "BLR", "GOI", "2027-01-10T10:00", "2027-01-10T11:10");
        assertThatThrownBy(() -> new Itinerary(List.of(delBom, blrGoi)))
                .hasMessageContaining("not connected");
    }

    @Test
    void rejectsImpossibleConnection() {
        FlightSegment tooEarly = segment("AI", "663", "BOM", "GOI", "2027-01-10T08:00", "2027-01-10T09:10");
        assertThatThrownBy(() -> new Itinerary(List.of(delBom, tooEarly)))
                .hasMessageContaining("departs before");
    }
}
