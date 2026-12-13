package com.travelplatform.tenancy;

public enum TenantStatus {
    /** Serving traffic. */
    ACTIVE,
    /** Known but switched off, for example during an offboarding or an incident. */
    SUSPENDED
}
