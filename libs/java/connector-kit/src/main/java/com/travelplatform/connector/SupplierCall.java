package com.travelplatform.connector;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * Per-call context from the gateway.
 *
 * @param tenant      the bank the search is for, for supplier-side reporting only; never use it to pick data
 * @param credentials this bank's credentials for this supplier (banks may hold their own supplier accounts)
 * @param deadline    the instant by which the connector must have answered
 * @param traceId     correlation id to send to the supplier where its API allows
 */
public record SupplierCall(String tenant, Map<String, String> credentials, Instant deadline, String traceId) {

    public SupplierCall {
        Objects.requireNonNull(tenant, "tenant");
        Objects.requireNonNull(deadline, "deadline");
        Objects.requireNonNull(traceId, "traceId");
        credentials = Map.copyOf(credentials);
    }

    @Override
    public String toString() {
        // Never print credentials.
        return "SupplierCall[tenant=" + tenant + ", deadline=" + deadline + ", traceId=" + traceId + "]";
    }
}
