package com.travelplatform.tenancy;

import java.util.Objects;

/** A tenant as the registry knows it. */
public record TenantRegistration(TenantId id, String displayName, TenantStatus status, TenantDatabase database) {

    public TenantRegistration {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(database, "database");
    }

    public boolean isActive() {
        return status == TenantStatus.ACTIVE;
    }
}
