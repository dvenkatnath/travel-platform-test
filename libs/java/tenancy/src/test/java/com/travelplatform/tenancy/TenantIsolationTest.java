package com.travelplatform.tenancy;

import static com.travelplatform.tenancy.DemoBanks.AURORA;
import static com.travelplatform.tenancy.DemoBanks.MERIDIAN;
import static com.travelplatform.tenancy.DemoBanks.SAFFRON;
import static com.travelplatform.tenancy.DemoBanks.database;
import static com.travelplatform.tenancy.DemoBanks.registration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelplatform.tenancy.jdbc.TenantRoutingDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** The guarantees the demo shows a bank: its data sits in its own database and nothing crosses over. */
class TenantIsolationTest {

    private TenantRoutingDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        TenantDirectory directory = new InMemoryTenantDirectory(List.of(
                registration(AURORA, database(AURORA), TenantStatus.ACTIVE),
                registration(MERIDIAN, database(MERIDIAN), TenantStatus.ACTIVE),
                registration(SAFFRON, database(SAFFRON), TenantStatus.SUSPENDED)));
        dataSource = new TenantRoutingDataSource(directory, true);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void eachBankWritesAndReadsOnlyItsOwnDatabase() {
        TenantContext.run(AURORA, () -> jdbc.update("INSERT INTO booking VALUES ('AUR-1', 'Asha')"));
        TenantContext.run(MERIDIAN, () -> jdbc.update("INSERT INTO booking VALUES ('MER-1', 'Rahul')"));

        TenantContext.run(AURORA, () -> assertThat(refs()).containsExactly("AUR-1"));
        TenantContext.run(MERIDIAN, () -> assertThat(refs()).containsExactly("MER-1"));
    }

    @Test
    void noTenantMeansNoConnection() {
        assertThatThrownBy(() -> jdbc.queryForList("SELECT ref FROM booking"))
                .isInstanceOf(TenantNotResolvedException.class);
        assertThat(dataSource.openPools()).isEmpty();
    }

    @Test
    void unknownAndSuspendedTenantsAreRefused() {
        assertThatThrownBy(() -> TenantContext.run(TenantId.of("nobank"), this::refs))
                .isInstanceOf(UnknownTenantException.class);
        assertThatThrownBy(() -> TenantContext.run(SAFFRON, this::refs))
                .hasMessage("Tenant 'saffron' cannot be served: status is SUSPENDED");
    }

    @Test
    void aMisconfiguredBankCannotReachAnotherBanksData() {
        String meridianDb = database(MERIDIAN);
        // Aurora's registry entry wrongly points at Meridian's database.
        TenantDirectory misconfigured = new InMemoryTenantDirectory(List.of(
                registration(AURORA, meridianDb, TenantStatus.ACTIVE)));
        try (TenantRoutingDataSource guarded = new TenantRoutingDataSource(misconfigured, true)) {
            JdbcTemplate guardedJdbc = new JdbcTemplate(guarded);
            assertThatThrownBy(() -> TenantContext.run(AURORA, () -> guardedJdbc.queryForList("SELECT ref FROM booking")))
                    .isInstanceOf(TenantDatabaseMismatchException.class);
            assertThat(guarded.openPools()).isEmpty();
        }
    }

    @Test
    void poolsOpenLazilyPerTenant() {
        TenantContext.run(AURORA, this::refs);
        assertThat(dataSource.openPools()).containsExactly(AURORA);
    }

    @Test
    void concurrentRequestsForDifferentBanksNeverCross() throws Exception {
        TenantContext.run(AURORA, () -> jdbc.update("INSERT INTO booking VALUES ('AUR-1', 'Asha')"));
        TenantContext.run(MERIDIAN, () -> jdbc.update("INSERT INTO booking VALUES ('MER-1', 'Rahul')"));

        List<Future<Boolean>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 400; i++) {
                TenantId tenant = i % 2 == 0 ? AURORA : MERIDIAN;
                String expected = tenant == AURORA ? "AUR-1" : "MER-1";
                results.add(pool.submit(() -> TenantContext.call(tenant, () -> refs().equals(List.of(expected)))));
            }
            for (Future<Boolean> result : results) {
                assertThat(result.get()).isTrue();
            }
        }
    }

    private List<String> refs() {
        return jdbc.queryForList("SELECT ref FROM booking ORDER BY ref", String.class);
    }
}
