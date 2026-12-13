package com.travelplatform.payments;

import com.travelplatform.model.Money;
import java.util.Objects;

/** @param reference our booking id, shown on the customer's statement */
public record AuthorizeRequest(Money amount, PaymentMethod method, String idempotencyKey, String reference) {

    public AuthorizeRequest {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(reference, "reference");
        if (amount.amount().signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }
}
