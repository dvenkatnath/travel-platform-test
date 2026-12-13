package com.travelplatform.tenancy;

import java.util.Collection;
import java.util.Optional;

/**
 * Looks tenants up. Backed by configuration for local and demo use today, and by the
 * control-plane tenant registry service from M1 onwards.
 */
public interface TenantDirectory {

    Optional<TenantRegistration> find(TenantId id);

    Collection<TenantRegistration> all();

    /** The registration of an active tenant, or {@link UnknownTenantException}. */
    default TenantRegistration requireActive(TenantId id) {
        TenantRegistration registration = find(id)
                .orElseThrow(() -> new UnknownTenantException(id.value(), "not registered"));
        if (!registration.isActive()) {
            throw new UnknownTenantException(id.value(), "status is " + registration.status());
        }
        return registration;
    }
}
