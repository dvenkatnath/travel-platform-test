package com.travelplatform.tenancy;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** A fixed set of tenants, for configuration-driven setups and tests. */
public final class InMemoryTenantDirectory implements TenantDirectory {

    private final Map<TenantId, TenantRegistration> tenants;

    public InMemoryTenantDirectory(Collection<TenantRegistration> registrations) {
        this.tenants = registrations.stream()
                .collect(Collectors.toUnmodifiableMap(TenantRegistration::id, Function.identity()));
    }

    @Override
    public Optional<TenantRegistration> find(TenantId id) {
        return Optional.ofNullable(tenants.get(id));
    }

    @Override
    public Collection<TenantRegistration> all() {
        return List.copyOf(tenants.values());
    }
}
