package com.travelplatform.srp;

import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.mock.MockSupplierConnector;
import com.travelplatform.connector.mock.MockSupplierProfile;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Offers from all three mock suppliers for one route, as the gateway would return them. */
public final class MockMarket {

    public static final LocalDate TODAY = LocalDate.of(2027, 1, 5);

    public static List<FareOffer> delBom() {
        FlightSearchRequest request = FlightSearchRequest.oneWay("DEL", "BOM", LocalDate.of(2027, 1, 15), PassengerMix.adults(1));
        List<FareOffer> all = new ArrayList<>();
        for (MockSupplierProfile p : List.of(MockSupplierProfile.skyline(), MockSupplierProfile.airhub(), MockSupplierProfile.farebox())) {
            all.addAll(new MockSupplierConnector(p.withLatency(Duration.ZERO, Duration.ZERO).withFailureRate(0))
                    .searchFlights(request, new SupplierCall("test", Map.of(), Instant.now().plusSeconds(5), "t")));
        }
        return all;
    }

    private MockMarket() {}
}
