package com.travelplatform.tenantconfig.domain;

import java.util.Objects;

public record Tenant(TenantKey id, String displayName, TenantStatus status) {

    public Tenant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(status, "status");
        if (displayName == null || displayName.isBlank() || displayName.length() > 100) {
            throw new InvalidConfigException("Display name must be 1 to 100 characters");
        }
    }
}
