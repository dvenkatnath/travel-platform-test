package com.travelplatform.tenancy.config;

import com.travelplatform.tenancy.TenantStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration under {@code tp.tenancy}. Example:
 *
 * <pre>
 * tp.tenancy.tenants.aurora.display-name: Aurora Bank
 * tp.tenancy.tenants.aurora.jdbc-url: jdbc:postgresql://localhost:5433/travel
 * tp.tenancy.tenants.aurora.username: aurora_app
 * tp.tenancy.tenants.aurora.password: ${AURORA_DB_PASSWORD}
 * </pre>
 */
@ConfigurationProperties(prefix = "tp.tenancy")
public class TenancyProperties {

    /** Check each tenant database's marker row before first use. Only switch off in throwaway tests. */
    private boolean verifyMarker = true;

    /** Path prefixes served without a tenant, such as health checks. */
    private List<String> openPaths = List.of("/actuator", "/error");

    private Map<String, Tenant> tenants = new LinkedHashMap<>();

    private final Migrations migrations = new Migrations();

    public boolean isVerifyMarker() { return verifyMarker; }
    public void setVerifyMarker(boolean verifyMarker) { this.verifyMarker = verifyMarker; }
    public List<String> getOpenPaths() { return openPaths; }
    public void setOpenPaths(List<String> openPaths) { this.openPaths = openPaths; }
    public Map<String, Tenant> getTenants() { return tenants; }
    public void setTenants(Map<String, Tenant> tenants) { this.tenants = tenants; }
    public Migrations getMigrations() { return migrations; }

    /** Per-bank schema migrations for the service, run at startup. */
    public static class Migrations {
        /** The service's own schema inside each bank database. Unset means no migrations run. */
        private String schema;
        private String location = "classpath:db/tenant";

        public String getSchema() { return schema; }
        public void setSchema(String schema) { this.schema = schema; }
        public String getLocation() { return location; }
        public void setLocation(String location) { this.location = location; }
    }

    public static class Tenant {
        private String displayName;
        private TenantStatus status = TenantStatus.ACTIVE;
        private String jdbcUrl;
        private String username;
        private String password;
        private int maxPoolSize = 5;

        public String getDisplayName() { return displayName; }
        public void setDisplayName(String displayName) { this.displayName = displayName; }
        public TenantStatus getStatus() { return status; }
        public void setStatus(TenantStatus status) { this.status = status; }
        public String getJdbcUrl() { return jdbcUrl; }
        public void setJdbcUrl(String jdbcUrl) { this.jdbcUrl = jdbcUrl; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public int getMaxPoolSize() { return maxPoolSize; }
        public void setMaxPoolSize(int maxPoolSize) { this.maxPoolSize = maxPoolSize; }
    }
}
