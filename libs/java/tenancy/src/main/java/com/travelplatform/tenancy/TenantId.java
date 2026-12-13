package com.travelplatform.tenancy;

import java.util.Objects;
import java.util.regex.Pattern;

/** Stable, lower-case identifier of a tenant (a bank), such as {@code aurora}. */
public record TenantId(String value) {

    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9-]{1,30}");

    public TenantId {
        Objects.requireNonNull(value, "value");
        if (!SLUG.matcher(value).matches()) {
            throw new IllegalArgumentException("Invalid tenant id: " + value);
        }
    }

    public static TenantId of(String value) {
        return new TenantId(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
