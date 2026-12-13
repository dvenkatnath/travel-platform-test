package com.travelplatform.tenancy;

/** A tenant's configured database is marked as belonging to a different tenant, or is not marked at all. */
public final class TenantDatabaseMismatchException extends TenancyException {

    public TenantDatabaseMismatchException(TenantId expected, String found) {
        super("Database configured for tenant '" + expected + "' is marked for '" + found + "'; refusing to connect");
    }
}
