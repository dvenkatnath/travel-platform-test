package com.travelplatform.model;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A person on a booking, named exactly as on their government ID. Personal data: lives only in
 * the bank's own database and in the call to the supplier that tickets it.
 *
 * @param gender      only needed when the title does not imply one (see {@link #effectiveGender()})
 * @param nationality two-letter ISO country code; Indian rules require it for foreign nationals
 *                    on domestic flights, so the customer app always asks for it. Null if unknown.
 */
public record Traveller(PaxType type, String title, String firstName, String lastName, LocalDate dateOfBirth,
                        Gender gender, String nationality) {

    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");

    public Traveller(PaxType type, String title, String firstName, String lastName, LocalDate dateOfBirth) {
        this(type, title, firstName, lastName, dateOfBirth, null, null);
    }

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
        if (nationality != null) {
            nationality = nationality.strip().toUpperCase(Locale.ROOT);
            if (nationality.isEmpty()) {
                nationality = null;
            } else if (!COUNTRY.matcher(nationality).matches()) {
                throw new IllegalArgumentException("nationality must be a two-letter country code");
            }
        }
    }

    /** The stated gender, or the one the title implies; empty when neither says. */
    public Optional<Gender> effectiveGender() {
        return gender != null ? Optional.of(gender) : Gender.fromTitle(title);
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
