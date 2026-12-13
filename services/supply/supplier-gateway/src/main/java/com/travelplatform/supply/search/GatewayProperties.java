package com.travelplatform.supply.search;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param searchBudget       how long a search waits for suppliers before answering with what it has
 * @param breakerThreshold   consecutive failures that open a supplier's circuit
 * @param breakerOpenFor     how long an open circuit skips the supplier before trying again
 */
@ConfigurationProperties(prefix = "tp.gateway")
public record GatewayProperties(Duration searchBudget, int breakerThreshold, Duration breakerOpenFor) {

    public GatewayProperties {
        if (searchBudget == null) searchBudget = Duration.ofSeconds(3);
        if (breakerThreshold <= 0) breakerThreshold = 5;
        if (breakerOpenFor == null) breakerOpenFor = Duration.ofSeconds(30);
    }
}
