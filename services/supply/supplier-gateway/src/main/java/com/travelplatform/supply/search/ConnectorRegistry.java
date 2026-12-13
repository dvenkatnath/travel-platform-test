package com.travelplatform.supply.search;

import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.model.SupplierId;
import java.time.Clock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Every connector deployed in this gateway, each with its own circuit breaker. */
@Component
public class ConnectorRegistry {

    public record Entry(SupplierConnector connector, CircuitBreaker breaker) {}

    private final Map<SupplierId, Entry> entries = new LinkedHashMap<>();

    public ConnectorRegistry(List<SupplierConnector> connectors, GatewayProperties properties, Clock clock) {
        for (SupplierConnector connector : connectors) {
            if (entries.containsKey(connector.id())) {
                throw new IllegalStateException("Two connectors claim supplier id " + connector.id());
            }
            entries.put(connector.id(), new Entry(connector,
                    new CircuitBreaker(properties.breakerThreshold(), properties.breakerOpenFor(), clock)));
        }
    }

    public Collection<Entry> all() {
        return entries.values();
    }

    public Optional<Entry> find(SupplierId id) {
        return Optional.ofNullable(entries.get(id));
    }
}
