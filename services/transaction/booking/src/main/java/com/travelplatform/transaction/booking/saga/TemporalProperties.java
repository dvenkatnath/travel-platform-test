package com.travelplatform.transaction.booking.saga;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param mode   {@code server} connects to a Temporal cluster at {@code target};
 *               {@code embedded} runs Temporal in-process, for tests and local demos without Docker
 */
@ConfigurationProperties(prefix = "tp.booking.temporal")
public record TemporalProperties(Mode mode, String target, String namespace) {

    public enum Mode { SERVER, EMBEDDED }

    public TemporalProperties {
        mode = mode == null ? Mode.SERVER : mode;
        target = target == null ? "localhost:7233" : target;
        namespace = namespace == null ? "default" : namespace;
    }
}
