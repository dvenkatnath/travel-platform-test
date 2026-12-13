package com.travelplatform.tenancy;

import java.util.Objects;

/**
 * Where one tenant's data lives. In the demo the password comes from configuration; in
 * production the registry hands back a secret reference resolved through AWS Secrets Manager.
 */
public record TenantDatabase(String jdbcUrl, String username, String password, int maxPoolSize) {

    public TenantDatabase {
        Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(password, "password");
        if (maxPoolSize < 1) {
            throw new IllegalArgumentException("maxPoolSize must be at least 1");
        }
    }

    @Override
    public String toString() {
        // Never print the password.
        return "TenantDatabase[jdbcUrl=" + jdbcUrl + ", username=" + username + ", maxPoolSize=" + maxPoolSize + "]";
    }
}
