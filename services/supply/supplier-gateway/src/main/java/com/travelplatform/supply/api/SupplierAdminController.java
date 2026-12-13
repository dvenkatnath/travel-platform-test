package com.travelplatform.supply.api;

import com.travelplatform.model.FareType;
import com.travelplatform.model.SupplierId;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import com.travelplatform.supply.search.ConnectorRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Supplier health and per-bank on/off switches, for the console (staff auth arrives with M6). */
@RestController
@RequestMapping("/api/v1")
class SupplierAdminController {

    record SupplierView(String id, String displayName, String version, Set<FareType> fareTypes, String circuit) {}

    record TenantSupplierView(String id, String displayName, boolean enabled, String circuit) {}

    record SwitchRequest(@NotNull Boolean enabled) {}

    private final ConnectorRegistry registry;
    private final SupplierEnablementStore enablement;

    SupplierAdminController(ConnectorRegistry registry, SupplierEnablementStore enablement) {
        this.registry = registry;
        this.enablement = enablement;
    }

    @GetMapping("/suppliers")
    List<SupplierView> suppliers() {
        return registry.all().stream()
                .map(e -> new SupplierView(e.connector().id().value(), e.connector().descriptor().displayName(),
                        e.connector().descriptor().version(), e.connector().descriptor().fareTypes(), e.breaker().state().name()))
                .toList();
    }

    @GetMapping("/tenants/{tenant}/suppliers")
    List<TenantSupplierView> tenantSuppliers(@PathVariable String tenant) {
        Tenants.require(tenant, enablement);
        Map<SupplierId, Boolean> settings = enablement.settings(tenant);
        return registry.all().stream()
                .map(e -> new TenantSupplierView(e.connector().id().value(), e.connector().descriptor().displayName(),
                        settings.getOrDefault(e.connector().id(), false), e.breaker().state().name()))
                .toList();
    }

    @PutMapping("/tenants/{tenant}/suppliers/{supplier}")
    TenantSupplierView switchSupplier(@PathVariable String tenant, @PathVariable String supplier,
                                      @Valid @RequestBody SwitchRequest request) {
        Tenants.require(tenant, enablement);
        ConnectorRegistry.Entry entry = registry.find(new SupplierId(supplier))
                .orElseThrow(() -> new IllegalArgumentException("No connector deployed for supplier " + supplier));
        enablement.set(tenant, entry.connector().id(), request.enabled());
        return new TenantSupplierView(supplier, entry.connector().descriptor().displayName(), request.enabled(),
                entry.breaker().state().name());
    }
}
