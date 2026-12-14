package com.travelplatform.transaction.booking.saga;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param mode             {@code server} connects to a Temporal cluster at {@code target};
 *                         {@code embedded} runs Temporal in-process, for tests and local demos without Docker
 * @param firstTicketCheck pause before checking back on a ticket the airline has not issued yet
 */
@ConfigurationProperties(prefix = "tp.booking.temporal")
public record TemporalProperties(Mode mode, String target, String namespace, Duration firstTicketCheck) {

    public enum Mode { SERVER, EMBEDDED }

    public TemporalProperties {
        mode = mode == null ? Mode.SERVER : mode;
        target = target == null ? "localhost:7233" : target;
        namespace = namespace == null ? "default" : namespace;
        firstTicketCheck = firstTicketCheck == null ? Duration.ofSeconds(20) : firstTicketCheck;
    }
}
