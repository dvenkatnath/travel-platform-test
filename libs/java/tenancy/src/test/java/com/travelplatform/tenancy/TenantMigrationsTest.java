package com.travelplatform.tenancy;

import static com.travelplatform.tenancy.DemoBanks.AURORA;
import static com.travelplatform.tenancy.DemoBanks.MERIDIAN;
import static com.travelplatform.tenancy.DemoBanks.SAFFRON;
import static com.travelplatform.tenancy.DemoBanks.database;
import static com.travelplatform.tenancy.DemoBanks.registration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.tenancy.flyway.TenantMigrations;
import com.travelplatform.tenancy.jdbc.TenantRoutingDataSource;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class TenantMigrationsTest {

    @Test
    void migratesEachActiveBankInItsOwnDatabase() {
        TenantDirectory directory = new InMemoryTenantDirectory(List.of(
                registration(AURORA, database(AURORA), TenantStatus.ACTIVE),
                registration(MERIDIAN, database(MERIDIAN), TenantStatus.ACTIVE),
                registration(SAFFRON, database(SAFFRON), TenantStatus.SUSPENDED)));
        try (TenantRoutingDataSource ds = new TenantRoutingDataSource(directory, true)) {
            List<String> migrated = new TenantMigrations(directory, ds, "notes", "classpath:db/tenant-test").migrateAll();
            assertThat(migrated).containsExactlyInAnyOrder("aurora", "meridian");

            JdbcTemplate jdbc = new JdbcTemplate(ds);
            TenantContext.run(AURORA, () -> jdbc.update("INSERT INTO \"notes\".note VALUES (1, 'aurora only')"));
            TenantContext.run(MERIDIAN, () -> assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM \"notes\".note", Integer.class)).isZero());
            // Running again is a no-op.
            assertThat(new TenantMigrations(directory, ds, "notes", "classpath:db/tenant-test").migrateAll()).hasSize(2);
        }
    }

    @Test
    void refusesToMigrateADatabaseOwnedBySomeoneElse() {
        TenantDirectory misconfigured = new InMemoryTenantDirectory(List.of(registration(AURORA, database(MERIDIAN), TenantStatus.ACTIVE)));
        try (TenantRoutingDataSource ds = new TenantRoutingDataSource(misconfigured, true)) {
            assertThatThrownBy(() -> new TenantMigrations(misconfigured, ds, "notes", "classpath:db/tenant-test").migrateAll())
                    .isInstanceOf(TenantDatabaseMismatchException.class);
        }
    }
}
