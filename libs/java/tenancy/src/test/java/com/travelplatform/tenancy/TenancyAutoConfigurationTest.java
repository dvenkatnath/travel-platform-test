package com.travelplatform.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.tenancy.config.TenancyAutoConfiguration;
import com.travelplatform.tenancy.jdbc.TenantRoutingDataSource;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

class TenancyAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TenancyAutoConfiguration.class));

    @Test
    void theOnlyDataSourceRoutesByTenantFromConfiguration() {
        String auroraDb = DemoBanks.database(DemoBanks.AURORA);
        runner.withPropertyValues(
                        "tp.tenancy.tenants.aurora.display-name=Aurora Bank",
                        "tp.tenancy.tenants.aurora.jdbc-url=" + auroraDb,
                        "tp.tenancy.tenants.aurora.username=sa",
                        "tp.tenancy.tenants.aurora.password=")
                .run(context -> {
                    assertThat(context).hasSingleBean(DataSource.class);
                    assertThat(context.getBean(DataSource.class)).isInstanceOf(TenantRoutingDataSource.class);
                    assertThat(context.getBean(TenantDirectory.class).requireActive(DemoBanks.AURORA).displayName())
                            .isEqualTo("Aurora Bank");
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    TenantContext.run(DemoBanks.AURORA, () ->
                            assertThat(jdbc.queryForObject("SELECT tenant_id FROM tp_tenant_marker", String.class))
                                    .isEqualTo("aurora"));
                });
    }
}
