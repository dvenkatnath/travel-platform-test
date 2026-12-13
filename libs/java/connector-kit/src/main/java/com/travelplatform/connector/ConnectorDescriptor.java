package com.travelplatform.connector;

import com.travelplatform.model.FareType;
import com.travelplatform.model.SupplierId;
import java.util.Objects;
import java.util.Set;

/**
 * What a connector is and what it can sell. The gateway uses {@code fareTypes} to skip suppliers
 * that cannot serve a special-fare search, and shows the rest in the console.
 */
public record ConnectorDescriptor(SupplierId id, String displayName, String version, Set<FareType> fareTypes) {

    public ConnectorDescriptor {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(version, "version");
        fareTypes = Set.copyOf(fareTypes);
        if (!fareTypes.contains(FareType.PUBLISHED)) {
            throw new IllegalArgumentException("Every connector must sell published fares");
        }
    }
}
