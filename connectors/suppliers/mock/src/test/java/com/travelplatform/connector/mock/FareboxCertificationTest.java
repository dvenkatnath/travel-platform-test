package com.travelplatform.connector.mock;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.certification.ConnectorCertificationSuite;
import java.time.Duration;

class FareboxCertificationTest extends ConnectorCertificationSuite {

    @Override
    protected SupplierConnector connector() {
        // Certification checks behaviour, not resilience: short latency, no random failures.
        return new MockSupplierConnector(MockSupplierProfile.farebox()
                .withLatency(Duration.ofMillis(5), Duration.ofMillis(20))
                .withFailureRate(0));
    }
}
