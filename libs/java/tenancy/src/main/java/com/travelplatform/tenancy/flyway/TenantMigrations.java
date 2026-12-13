package com.travelplatform.tenancy.flyway;

import com.travelplatform.tenancy.TenantContext;
import com.travelplatform.tenancy.TenantDirectory;
import com.travelplatform.tenancy.TenantRegistration;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Migrates one service's schema in every active bank's own database, one bank at a time,
 * through the tenant-routing data source (so the ownership marker is checked first). A failure
 * stops the service from starting: serving a bank on a half-migrated schema is worse than not
 * serving it. Production runs the same code in waves from the deploy pipeline (ADR 0002).
 */
public final class TenantMigrations {

    private static final Logger log = LoggerFactory.getLogger(TenantMigrations.class);

    private final TenantDirectory directory;
    private final DataSource routingDataSource;
    private final String schema;
    private final String location;

    /**
     * @param schema   the service's own schema inside each bank database, such as {@code booking}
     * @param location Flyway location of the service's tenant migrations, such as {@code classpath:db/tenant}
     */
    public TenantMigrations(TenantDirectory directory, DataSource routingDataSource, String schema, String location) {
        this.directory = directory;
        this.routingDataSource = routingDataSource;
        this.schema = schema;
        this.location = location;
    }

    /** Migrates every active bank; returns the banks migrated, in order. */
    public List<String> migrateAll() {
        List<String> migrated = new ArrayList<>();
        for (TenantRegistration tenant : directory.all()) {
            if (!tenant.isActive()) {
                continue;
            }
            TenantContext.run(tenant.id(), () -> {
                MigrateResult result = Flyway.configure()
                        .dataSource(routingDataSource)
                        .schemas(schema)
                        .defaultSchema(schema)
                        .createSchemas(true)
                        .locations(location)
                        .load()
                        .migrate();
                log.info("Tenant {}: schema {} at version {} ({} migrations applied)",
                        tenant.id(), schema, result.targetSchemaVersion, result.migrationsExecuted);
            });
            migrated.add(tenant.id().value());
        }
        return migrated;
    }
}
