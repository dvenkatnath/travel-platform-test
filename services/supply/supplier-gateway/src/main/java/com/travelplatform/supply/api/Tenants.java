package com.travelplatform.supply.api;

import com.travelplatform.supply.enablement.SupplierEnablementStore;
import java.util.regex.Pattern;

final class Tenants {

    private static final Pattern SLUG = Pattern.compile("[a-z][a-z0-9-]{1,30}");

    /** The tenant if it is well formed and known to the gateway; otherwise {@link UnknownTenantException}. */
    static String require(String tenant, SupplierEnablementStore enablement) {
        if (tenant == null || !SLUG.matcher(tenant).matches() || !enablement.knowsTenant(tenant)) {
            throw new UnknownTenantException();
        }
        return tenant;
    }

    static final class UnknownTenantException extends RuntimeException {
        UnknownTenantException() {
            super("Tenant cannot be served");
        }
    }

    private Tenants() {}
}
