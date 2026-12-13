package com.travelplatform.supply;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.mock.MockSupplierConnector;
import com.travelplatform.connector.mock.MockSupplierProfile;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.SupplierId;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import com.travelplatform.supply.search.ConnectorRegistry;
import com.travelplatform.supply.search.FlightSearchService;
import com.travelplatform.supply.search.GatewayProperties;
import com.travelplatform.supply.search.SearchResult;
import com.travelplatform.supply.search.SupplierOutcome.Status;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlightSearchServiceTest {

    private final FlightSearchRequest request =
            FlightSearchRequest.oneWay("BLR", "GOI", LocalDate.of(2027, 2, 1), PassengerMix.adults(1));

    private static SupplierEnablementStore allOn(List<SupplierConnector> connectors) {
        return new SupplierEnablementStore(null) {
            @Override
            public List<SupplierId> enabledSuppliers(String tenant) {
                return connectors.stream().map(SupplierConnector::id).toList();
            }
        };
    }

    @Test
    void aSlowSupplierCostsAtMostTheBudget() {
        SupplierConnector fast = new MockSupplierConnector(MockSupplierProfile.airhub()
                .withLatency(Duration.ofMillis(5), Duration.ofMillis(10)));
        SupplierConnector slow = new MockSupplierConnector(MockSupplierProfile.skyline()
                .withLatency(Duration.ofSeconds(10), Duration.ofSeconds(10)));
        List<SupplierConnector> connectors = List.of(fast, slow);
        GatewayProperties props = new GatewayProperties(Duration.ofMillis(300), 5, Duration.ofSeconds(30));
        try (FlightSearchService service = new FlightSearchService(
                new ConnectorRegistry(connectors, props, Clock.systemUTC()), allOn(connectors), props, Clock.systemUTC())) {
            long start = System.nanoTime();
            SearchResult result = service.search("aurora", request);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1500));
            assertThat(result.offers()).isNotEmpty().allMatch(o -> o.supplierId().equals(fast.id()));
            assertThat(result.suppliers()).anyMatch(o -> o.supplier().equals(slow.id()) && o.status() == Status.TIMEOUT);
        }
    }

    @Test
    void aRepeatedlyFailingSupplierIsSkippedOnceItsCircuitOpens() {
        SupplierConnector down = new MockSupplierConnector(MockSupplierProfile.farebox()
                .withLatency(Duration.ZERO, Duration.ZERO).withFailureRate(0.9999));
        List<SupplierConnector> connectors = List.of(down);
        GatewayProperties props = new GatewayProperties(Duration.ofSeconds(1), 2, Duration.ofMinutes(1));
        try (FlightSearchService service = new FlightSearchService(
                new ConnectorRegistry(connectors, props, Clock.systemUTC()), allOn(connectors), props, Clock.systemUTC())) {
            service.search("aurora", request);
            service.search("aurora", request);
            assertThat(service.search("aurora", request).suppliers().getFirst().status()).isEqualTo(Status.SKIPPED_CIRCUIT_OPEN);
        }
    }
}
