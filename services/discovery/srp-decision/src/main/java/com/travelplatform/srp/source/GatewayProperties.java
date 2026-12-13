package com.travelplatform.srp.source;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param timeout must exceed the gateway's own search budget so we get its partial answer */
@ConfigurationProperties(prefix = "tp.srp.supplier-gateway")
public record GatewayProperties(URI url, Duration timeout) {

    public GatewayProperties {
        if (url == null) url = URI.create("http://localhost:8082");
        if (timeout == null) timeout = Duration.ofSeconds(5);
    }
}
