package com.travelplatform.supply.enablement;

import com.travelplatform.model.SupplierId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which suppliers each bank has switched on. Read on every search, so a switch takes effect on
 * the next search. Lives in the gateway's own schema of the control-plane database.
 */
@Repository
public class SupplierEnablementStore {

    private final JdbcClient jdbc;

    public SupplierEnablementStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean knowsTenant(String tenant) {
        return jdbc.sql("SELECT COUNT(*) FROM supplier_enablement WHERE tenant_id = ?")
                .param(tenant).query(Integer.class).single() > 0;
    }

    public List<SupplierId> enabledSuppliers(String tenant) {
        return jdbc.sql("SELECT supplier_id FROM supplier_enablement WHERE tenant_id = ? AND enabled = TRUE ORDER BY supplier_id")
                .param(tenant)
                .query((rs, n) -> new SupplierId(rs.getString(1)))
                .list();
    }

    public Map<SupplierId, Boolean> settings(String tenant) {
        return jdbc.sql("SELECT supplier_id, enabled FROM supplier_enablement WHERE tenant_id = ?")
                .param(tenant)
                .query((rs, n) -> Map.entry(new SupplierId(rs.getString(1)), rs.getBoolean(2)))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Transactional
    public void set(String tenant, SupplierId supplier, boolean enabled) {
        int updated = jdbc.sql("UPDATE supplier_enablement SET enabled = ?, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ? AND supplier_id = ?")
                .params(enabled, tenant, supplier.value())
                .update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO supplier_enablement (tenant_id, supplier_id, enabled) VALUES (?, ?, ?)")
                    .params(tenant, supplier.value(), enabled)
                    .update();
        }
    }
}
