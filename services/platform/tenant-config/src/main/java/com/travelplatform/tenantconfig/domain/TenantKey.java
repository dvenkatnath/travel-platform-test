package com.travelplatform.tenantconfig.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/** Validated tenant identifier as used in URLs and the registry, such as {@code aurora}. */
public record TenantKey(String value) {

    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9-]{1,30}");

    public TenantKey {
        Objects.requireNonNull(value, "value");
        if (!SLUG.matcher(value).matches()) {
            throw new InvalidConfigException("Invalid tenant id: " + value);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
