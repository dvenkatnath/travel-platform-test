package com.travelplatform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RequestValidationTest {

    @Test
    void passengerRulesFollowAirlineLimits() {
        assertThat(new PassengerMix(2, 1, 2).total()).isEqualTo(5);
        assertThatThrownBy(() -> new PassengerMix(0, 1, 0)).hasMessageContaining("adult");
        assertThatThrownBy(() -> new PassengerMix(1, 0, 2)).hasMessageContaining("infant");
        assertThatThrownBy(() -> new PassengerMix(5, 5, 0)).hasMessageContaining("seated");
    }

    @Test
    void searchNeedsDistinctAirportsAndOrderedDates() {
        LocalDate day = LocalDate.of(2027, 1, 10);
        assertThat(FlightSearchRequest.oneWay("del", "bom", day, PassengerMix.adults(1)).origin().value()).isEqualTo("DEL");
        assertThatThrownBy(() -> FlightSearchRequest.oneWay("DEL", "DEL", day, PassengerMix.adults(1)))
                .hasMessageContaining("differ");
        assertThatThrownBy(() -> new FlightSearchRequest(AirportCode.of("DEL"), AirportCode.of("BOM"), day,
                Optional.of(day.minusDays(1)), PassengerMix.adults(1), CabinClass.ECONOMY))
                .hasMessageContaining("before departure");
    }

    @Test
    void identifiersAreValidated() {
        assertThatThrownBy(() -> AirportCode.of("DELHI")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SupplierId("Trip Jack")).isInstanceOf(IllegalArgumentException.class);
        assertThat(FareType.STUDENT.requiresEligibility()).isTrue();
        assertThat(FareType.PUBLISHED.requiresEligibility()).isFalse();
    }
}
