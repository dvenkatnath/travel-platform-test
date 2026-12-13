package com.travelplatform.payments;

import java.util.Objects;

/**
 * How the customer pays. {@code token} is the gateway's card token or the customer's UPI id,
 * never a card number.
 */
public record PaymentMethod(Type type, String token) {

    public enum Type { CARD, UPI }

    public PaymentMethod {
        Objects.requireNonNull(type, "type");
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("token is required");
        }
        if (type == Type.CARD && token.replaceAll("[ -]", "").matches("\\d{12,19}")) {
            throw new IllegalArgumentException("Send a card token, never a card number");
        }
        if (type == Type.UPI && !token.matches("[a-zA-Z0-9.\\-_]{2,256}@[a-zA-Z]{2,64}")) {
            throw new IllegalArgumentException("UPI id is not valid");
        }
    }

    @Override
    public String toString() {
        return "PaymentMethod[" + type + "]";
    }
}
