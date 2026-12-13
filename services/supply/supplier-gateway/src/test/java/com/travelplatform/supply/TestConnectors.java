package com.travelplatform.supply;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.mock.MockSupplierConnector;
import com.travelplatform.connector.mock.MockSupplierProfile;
import java.time.Duration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Fast, deterministic versions of the demo suppliers; farebox is made to always fail. */
@TestConfiguration(proxyBeanMethods = false)
public class TestConnectors {

    static MockSupplierProfile fast(MockSupplierProfile p) {
        return p.withLatency(Duration.ofMillis(1), Duration.ofMillis(5)).withFailureRate(0);
    }

    @Bean
    SupplierConnector skyline() {
        return new MockSupplierConnector(fast(MockSupplierProfile.skyline()));
    }

    @Bean
    SupplierConnector airhub() {
        return new MockSupplierConnector(fast(MockSupplierProfile.airhub()));
    }

    @Bean
    SupplierConnector farebox() {
        return new MockSupplierConnector(fast(MockSupplierProfile.farebox()).withFailureRate(0.9999));
    }
}
