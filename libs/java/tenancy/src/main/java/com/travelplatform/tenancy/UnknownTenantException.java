package com.travelplatform.tenancy;

/** The tenant is not in the registry, or is not active. */
public final class UnknownTenantException extends TenancyException {

    private final String tenant;

    public UnknownTenantException(String tenant, String reason) {
        super("Tenant '" + tenant + "' cannot be served: " + reason);
        this.tenant = tenant;
    }

    public String tenant() {
        return tenant;
    }
}
