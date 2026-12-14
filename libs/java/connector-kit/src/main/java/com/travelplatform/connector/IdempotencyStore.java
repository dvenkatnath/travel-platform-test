package com.travelplatform.connector;

import com.travelplatform.model.SupplierId;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Durable memory of which supplier booking an idempotency key created, for connectors whose
 * supplier cannot look a booking up by our key. The gateway provides a database-backed store,
 * so a retry that lands on another gateway instance, or after a restart, still finds the first
 * booking instead of creating a second one.
 */
public interface IdempotencyStore {

    /** The supplier's reference recorded for this key, if any. */
    Optional<String> find(SupplierId supplier, String idempotencyKey);

    /**
     * Records the supplier's reference for a key. If the key already has one, that first one is
     * kept and returned, so two racing calls agree on a single booking.
     */
    String remember(SupplierId supplier, String idempotencyKey, String supplierRef);

    /** For tests and single-instance demos. Forgets everything on restart. */
    static IdempotencyStore inMemory() {
        Map<String, String> refs = new ConcurrentHashMap<>();
        return new IdempotencyStore() {
            @Override
            public Optional<String> find(SupplierId supplier, String idempotencyKey) {
                return Optional.ofNullable(refs.get(supplier.value() + "\n" + idempotencyKey));
            }

            @Override
            public String remember(SupplierId supplier, String idempotencyKey, String supplierRef) {
                String existing = refs.putIfAbsent(supplier.value() + "\n" + idempotencyKey, supplierRef);
                return existing != null ? existing : supplierRef;
            }
        };
    }
}
