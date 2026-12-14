package com.travelplatform.supply.booking;

import com.travelplatform.connector.IdempotencyStore;
import com.travelplatform.model.SupplierId;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** {@link IdempotencyStore} in the gateway's own schema, shared by every gateway instance. */
@Repository
public class JdbcIdempotencyStore implements IdempotencyStore {

    private final JdbcClient jdbc;

    public JdbcIdempotencyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<String> find(SupplierId supplier, String idempotencyKey) {
        return jdbc.sql("SELECT supplier_ref FROM supplier_booking_keys WHERE supplier_id = ? AND idempotency_key = ?")
                .params(supplier.value(), idempotencyKey)
                .query(String.class)
                .optional();
    }

    @Override
    public String remember(SupplierId supplier, String idempotencyKey, String supplierRef) {
        try {
            jdbc.sql("INSERT INTO supplier_booking_keys (supplier_id, idempotency_key, supplier_ref) VALUES (?, ?, ?)")
                    .params(supplier.value(), idempotencyKey, supplierRef)
                    .update();
            return supplierRef;
        } catch (DuplicateKeyException raced) {
            return find(supplier, idempotencyKey).orElseThrow(() -> raced);
        }
    }
}
