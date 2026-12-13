package com.travelplatform.transaction.booking.clients;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the platform services the saga calls live. */
@ConfigurationProperties(prefix = "tp.booking.services")
public record ServicesProperties(String srp, String supplierGateway, String loyalty, String payments, Duration timeout) {

    public ServicesProperties {
        srp = srp == null ? "http://localhost:8083" : srp;
        supplierGateway = supplierGateway == null ? "http://localhost:8082" : supplierGateway;
        loyalty = loyalty == null ? "http://localhost:8086" : loyalty;
        payments = payments == null ? "http://localhost:8085" : payments;
        timeout = timeout == null ? Duration.ofSeconds(35) : timeout;
    }
}
