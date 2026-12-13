package com.travelplatform.tenancy;

/** Work that needs a tenant ran without one. Always a bug or a missing header, never a fallback case. */
public final class TenantNotResolvedException extends TenancyException {

    public TenantNotResolvedException() {
        super("No tenant in context; refusing to choose a database");
    }
}
