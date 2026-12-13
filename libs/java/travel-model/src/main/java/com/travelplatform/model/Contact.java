package com.travelplatform.model;

import java.util.Objects;

/** Where the airline and we send booking updates. Personal data, like {@link Traveller}. */
public record Contact(String email, String phone) {

    public Contact {
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(phone, "phone");
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("email is not valid");
        }
        if (!phone.matches("\\+?[0-9 ]{8,16}")) {
            throw new IllegalArgumentException("phone is not valid");
        }
    }

    @Override
    public String toString() {
        return "Contact[redacted]";
    }
}
