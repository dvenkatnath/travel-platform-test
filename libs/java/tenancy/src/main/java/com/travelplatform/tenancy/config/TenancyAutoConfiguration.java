package com.travelplatform.tenancy.config;

import com.travelplatform.tenancy.InMemoryTenantDirectory;
import com.travelplatform.tenancy.TenantDatabase;
import com.travelplatform.tenancy.TenantDirectory;
import com.travelplatform.tenancy.TenantId;
import com.travelplatform.tenancy.TenantRegistration;
import com.travelplatform.tenancy.flyway.TenantMigrations;
import com.travelplatform.tenancy.jdbc.TenantRoutingDataSource;
import com.travelplatform.tenancy.web.TenantHeaderFilter;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires tenancy into any Spring Boot service that has this library on its classpath: the
 * service's only {@link DataSource} becomes the tenant-routing one, and web requests get their
 * tenant from the gateway header. Runs before Spring Boot's own DataSource setup so no shared,
 * tenant-less database can be created by accident.
 */
@AutoConfiguration(beforeName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@EnableConfigurationProperties(TenancyProperties.class)
public class TenancyAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public TenantDirectory tenantDirectory(TenancyProperties properties) {
        List<TenantRegistration> registrations = properties.getTenants().entrySet().stream()
                .map(e -> {
                    TenancyProperties.Tenant t = e.getValue();
                    return new TenantRegistration(
                            TenantId.of(e.getKey()),
                            t.getDisplayName() == null ? e.getKey() : t.getDisplayName(),
                            t.getStatus(),
                            new TenantDatabase(t.getJdbcUrl(), t.getUsername(), t.getPassword(), t.getMaxPoolSize()));
                })
                .toList();
        return new InMemoryTenantDirectory(registrations);
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean(DataSource.class)
    public TenantRoutingDataSource tenantRoutingDataSource(TenantDirectory directory, TenancyProperties properties) {
        return new TenantRoutingDataSource(directory, properties.isVerifyMarker());
    }

    /**
     * Runs the service's per-bank migrations at startup when {@code tp.tenancy.migrations.schema}
     * is set. The service should set {@code spring.flyway.enabled=false}: there is no shared
     * database for Spring Boot's own Flyway to migrate.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.flywaydb.core.Flyway")
    @ConditionalOnProperty(prefix = "tp.tenancy.migrations", name = "schema")
    static class Migrations {

        @Bean
        @ConditionalOnMissingBean
        TenantMigrations tenantMigrations(TenantDirectory directory, DataSource dataSource, TenancyProperties properties) {
            TenantMigrations migrations = new TenantMigrations(directory, dataSource,
                    properties.getMigrations().getSchema(), properties.getMigrations().getLocation());
            migrations.migrateAll();
            return migrations;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "org.springframework.web.filter.OncePerRequestFilter")
    static class Web {

        @Bean
        @ConditionalOnMissingBean
        TenantHeaderFilter tenantHeaderFilter(TenantDirectory directory, TenancyProperties properties) {
            return new TenantHeaderFilter(directory, properties.getOpenPaths());
        }
    }
}
