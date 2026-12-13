package com.travelplatform.model;

import java.util.Objects;
import java.util.regex.Pattern;

/** Stable identifier of a supplier connector, such as {@code tripjack} or {@code mock-skyline}. */
public record SupplierId(String value) {

    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9-]{1,39}");

    public SupplierId {
        Objects.requireNonNull(value, "value");
        if (!SLUG.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid supplier id: " + value);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
