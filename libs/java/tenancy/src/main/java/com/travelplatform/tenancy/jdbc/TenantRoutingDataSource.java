package com.travelplatform.tenancy.jdbc;

import com.travelplatform.tenancy.TenantContext;
import com.travelplatform.tenancy.TenantDatabase;
import com.travelplatform.tenancy.TenantDatabaseMismatchException;
import com.travelplatform.tenancy.TenantDirectory;
import com.travelplatform.tenancy.TenantId;
import com.travelplatform.tenancy.TenantRegistration;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.datasource.AbstractDataSource;

/**
 * A {@link javax.sql.DataSource} that hands out connections to the current tenant's own database.
 *
 * <p>Pools are created lazily on a tenant's first request, so a service started for 50 banks only
 * holds connections for the banks it is actually serving. Before a new pool is used, the
 * database's marker row is checked against the tenant it was configured for.
 *
 * <p>There is deliberately no default database: without a tenant in context this throws.
 */
public final class TenantRoutingDataSource extends AbstractDataSource implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(TenantRoutingDataSource.class);

    private final TenantDirectory directory;
    private final boolean verifyMarker;
    private final ConcurrentMap<TenantId, HikariDataSource> pools = new ConcurrentHashMap<>();

    public TenantRoutingDataSource(TenantDirectory directory, boolean verifyMarker) {
        this.directory = directory;
        this.verifyMarker = verifyMarker;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return poolFor(TenantContext.require()).getConnection();
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        throw new SQLException("Per-call credentials are not supported; credentials come from the tenant registry");
    }

    /** Tenants whose pools are currently open, for metrics and tests. */
    public List<TenantId> openPools() {
        return new ArrayList<>(pools.keySet());
    }

    /** Closes and forgets a tenant's pool, for example after its credentials rotate or it is suspended. */
    public void evict(TenantId tenant) {
        HikariDataSource pool = pools.remove(tenant);
        if (pool != null) {
            pool.close();
            log.info("Closed connection pool for tenant {}", tenant);
        }
    }

    @Override
    public void close() {
        pools.keySet().forEach(this::evict);
    }

    private HikariDataSource poolFor(TenantId tenant) {
        // Checked on every call so a tenant suspended in the registry stops being served at once.
        TenantRegistration registration = directory.requireActive(tenant);
        return pools.computeIfAbsent(tenant, id -> openPool(id, registration.database()));
    }

    private HikariDataSource openPool(TenantId tenant, TenantDatabase database) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("tenant-" + tenant);
        config.setJdbcUrl(database.jdbcUrl());
        config.setUsername(database.username());
        config.setPassword(database.password());
        config.setMaximumPoolSize(database.maxPoolSize());
        config.setMinimumIdle(0);
        HikariDataSource pool = new HikariDataSource(config);
        try {
            if (verifyMarker) {
                verifyOwnership(tenant, pool);
            }
        } catch (RuntimeException e) {
            pool.close();
            throw e;
        }
        log.info("Opened connection pool for tenant {} ({})", tenant, database.jdbcUrl());
        return pool;
    }

    private static void verifyOwnership(TenantId tenant, HikariDataSource pool) {
        try (Connection connection = pool.getConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery(TenantMarker.SELECT_SQL)) {
            List<String> owners = new ArrayList<>();
            while (rows.next()) {
                owners.add(rows.getString(1));
            }
            if (owners.size() != 1 || !owners.getFirst().equals(tenant.value())) {
                throw new TenantDatabaseMismatchException(tenant, owners.isEmpty() ? "nobody" : String.join(",", owners));
            }
        } catch (SQLException e) {
            throw new TenantDatabaseMismatchException(tenant, "unreadable marker (" + e.getMessage() + ")");
        }
    }
}
