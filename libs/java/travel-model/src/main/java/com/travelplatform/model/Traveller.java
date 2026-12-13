package com.travelplatform.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A person on a booking, named exactly as on their government ID. Personal data: lives only in
 * the bank's own database and in the call to the supplier that tickets it.
 */
public record Traveller(PaxType type, String title, String firstName, String lastName, LocalDate dateOfBirth) {

    public Traveller {
        Objects.requireNonNull(type, "type");
        requireName(firstName, "firstName");
        requireName(lastName, "lastName");
        if (type != PaxType.ADULT && dateOfBirth == null) {
            throw new IllegalArgumentException("Children and infants need a date of birth");
        }
        title = title == null ? "" : title.strip();
        firstName = firstName.strip();
        lastName = lastName.strip();
    }

    private static void requireName(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        if (!value.strip().matches("[\\p{L} .'-]{1,40}")) {
            throw new IllegalArgumentException(field + " may only hold letters, spaces, dots, apostrophes and hyphens");
        }
    }

    @Override
    public String toString() {
        // Keep names out of logs.
        return "Traveller[" + type + "]";
    }
}
