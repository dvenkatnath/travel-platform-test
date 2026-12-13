package com.travelplatform.payments;

import com.travelplatform.model.Money;
import java.util.Objects;

/**
 * @param methodLabel what the customer recognises, such as "Visa ending 4242" or "asha@okaurora"
 */
public record Authorization(String id, Status status, Money amount, String methodLabel, String declineReason) {

    public enum Status { AUTHORIZED, DECLINED, CAPTURED, VOIDED }

    public Authorization {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(amount, "amount");
    }

    public Authorization with(Status next) {
        return new Authorization(id, next, amount, methodLabel, declineReason);
    }
}
