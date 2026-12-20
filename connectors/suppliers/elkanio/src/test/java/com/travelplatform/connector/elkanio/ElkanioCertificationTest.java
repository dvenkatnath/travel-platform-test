package com.travelplatform.connector.elkanio;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.certification.ConnectorCertificationSuite;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;

/** The same certification every connector passes, run against the in-process fake ELKANIO. */
class ElkanioCertificationTest extends ConnectorCertificationSuite {

    private final FakeElkanio elkanio;
    private final ElkanioConnector connector;

    ElkanioCertificationTest() throws IOException {
        elkanio = new FakeElkanio();
        connector = new ElkanioConnector(
                new ElkanioSettings(elkanio.baseUri(), FakeElkanio.REFRESH, null, null, Duration.ofMillis(20), null),
                HttpClient.newHttpClient(), Clock.systemUTC());
    }

    @Override
    protected SupplierConnector connector() {
        // One instance per test: like the gateway's single bean, re-price and book need the search it ran.
        return connector;
    }

    @AfterEach
    void stop() {
        elkanio.close();
    }
}
