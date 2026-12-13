package com.travelplatform.model;

import java.util.Objects;
import java.util.regex.Pattern;

/** A three-letter IATA airport or city code, such as DEL or BOM. */
public record AirportCode(String value) {

    private static final Pattern IATA = Pattern.compile("[A-Z]{3}");

    public AirportCode {
        Objects.requireNonNull(value, "value");
        if (!IATA.matcher(value).matches()) {
            throw new IllegalArgumentException("Not an IATA code: " + value);
        }
    }

    public static AirportCode of(String value) {
        return new AirportCode(value.trim().toUpperCase(java.util.Locale.ROOT));
    }

    @Override
    public String toString() {
        return value;
    }
}
