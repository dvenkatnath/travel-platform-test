package com.travelplatform.supply.search;

import com.travelplatform.model.SupplierId;

/** What happened with one supplier during one search, shown in the console and logs. */
public record SupplierOutcome(SupplierId supplier, Status status, int offers, long latencyMs, String detail) {

    public enum Status {
        OK,
        TIMEOUT,
        ERROR,
        /** Not called: its circuit is open after repeated failures. */
        SKIPPED_CIRCUIT_OPEN
    }
}
