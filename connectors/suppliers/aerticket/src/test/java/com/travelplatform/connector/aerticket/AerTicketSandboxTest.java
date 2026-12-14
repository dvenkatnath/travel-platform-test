package com.travelplatform.connector.aerticket;

import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.certification.ConnectorCertificationSuite;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * The certification suite against AerTicket's real dev environment. Skipped unless the sandbox
 * credentials are in the environment:
 *
 * <pre>
 * AERTICKET_BASE_URL=https://dev-booking.elkanio.com/api AERTICKET_REFRESH_TOKEN=... ./gradlew :aerticket:test
 * </pre>
 *
 * It books and then cancels real sandbox tickets, so run it by hand, not on every build.
 */
@EnabledIfEnvironmentVariable(named = "AERTICKET_REFRESH_TOKEN", matches = ".+")
class AerTicketSandboxTest extends ConnectorCertificationSuite {

    @Override
    protected SupplierConnector connector() {
        String baseUrl = System.getenv().getOrDefault("AERTICKET_BASE_URL", "https://dev-booking.elkanio.com/api");
        return new AerTicketConnector(AerTicketSettings.of(URI.create(baseUrl), System.getenv("AERTICKET_REFRESH_TOKEN")),
                IdempotencyStore.inMemory());
    }

    /** Real aggregator searches take longer than a mock; this is what we need to learn from the sandbox. */
    @Override
    protected Duration searchBudget() {
        return Duration.ofSeconds(8);
    }
}
