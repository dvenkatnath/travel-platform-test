package com.travelplatform.connector.aerticket;

import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.certification.ConnectorCertificationSuite;
import com.travelplatform.model.FareType;
import com.travelplatform.model.SupplierId;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * The platform's certification suite against the AerTicket stand-in. Once sandbox credentials
 * arrive, the same suite runs against AerTicket's dev environment (see {@code AerTicketSandboxTest}).
 */
class AerTicketCertificationTest extends ConnectorCertificationSuite {

    private static AerTicketStandIn standIn;

    @BeforeAll
    static void start() throws IOException {
        standIn = new AerTicketStandIn();
    }

    @AfterAll
    static void stop() {
        standIn.close();
    }

    static AerTicketSettings settings(AerTicketStandIn standIn) {
        return new AerTicketSettings(new SupplierId("aerticket"), standIn.baseUrl(), AerTicketStandIn.REFRESH_TOKEN,
                Map.of(FareType.PUBLISHED, "Regular", FareType.STUDENT, "Student"), Duration.ofMillis(50));
    }

    @Override
    protected SupplierConnector connector() {
        return new AerTicketConnector(settings(standIn), IdempotencyStore.inMemory(), HttpClient.newHttpClient(), Clock.systemUTC());
    }
}
