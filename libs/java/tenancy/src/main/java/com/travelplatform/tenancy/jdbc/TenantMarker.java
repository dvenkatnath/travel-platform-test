package com.travelplatform.tenancy.jdbc;

/**
 * Every tenant database holds one row in {@code tp_tenant_marker} naming the tenant that owns it.
 * Onboarding writes it once when the database is created.
 */
public final class TenantMarker {

    public static final String TABLE = "tp_tenant_marker";
    public static final String CREATE_SQL =
            "CREATE TABLE IF NOT EXISTS " + TABLE + " (tenant_id VARCHAR(32) PRIMARY KEY, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)";
    public static final String SELECT_SQL = "SELECT tenant_id FROM " + TABLE;

    private TenantMarker() {}
}
