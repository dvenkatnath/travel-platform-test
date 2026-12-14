-- Which supplier booking each idempotency key created, for suppliers that cannot look a booking
-- up by our key (AerTicket). A retry of the booking saga, on any gateway instance, finds the
-- first booking here instead of creating a second one. Holds supplier ids only, no personal data.

CREATE TABLE supplier_booking_keys (
    supplier_id     VARCHAR(40)  NOT NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    supplier_ref    VARCHAR(120) NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (supplier_id, idempotency_key)
);
