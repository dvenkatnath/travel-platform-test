package com.travelplatform.connector;

import com.travelplatform.model.SupplierId;

/** A supplier failed. {@link Kind} tells the gateway whether it counts against the circuit breaker. */
public class SupplierException extends RuntimeException {

    public enum Kind {
        /** The supplier did not answer in time. */
        TIMEOUT,
        /** The supplier is down or rejected the call (5xx, connection refused, auth failure). */
        UNAVAILABLE,
        /** The supplier answered, but with data we could not map. A connector bug or an API change. */
        INVALID_RESPONSE
    }

    private final SupplierId supplier;
    private final Kind kind;

    public SupplierException(SupplierId supplier, Kind kind, String message, Throwable cause) {
        super(supplier + ": " + message, cause);
        this.supplier = supplier;
        this.kind = kind;
    }

    public SupplierException(SupplierId supplier, Kind kind, String message) {
        this(supplier, kind, message, null);
    }

    public SupplierId supplier() {
        return supplier;
    }

    public Kind kind() {
        return kind;
    }
}
