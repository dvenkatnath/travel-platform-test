package com.travelplatform.srp.store;

import com.travelplatform.srp.policy.SrpPolicy;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** One SRP policy per bank, stored as JSON in the service's own control-plane schema. */
@Repository
public class PolicyStore {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public PolicyStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<SrpPolicy> find(String tenant) {
        return jdbc.sql("SELECT policy_json FROM srp_policy WHERE tenant_id = ?")
                .param(tenant)
                .query(String.class)
                .optional()
                .map(text -> json.readValue(text, SrpPolicy.class));
    }

    public void save(String tenant, SrpPolicy policy) {
        String text = json.writeValueAsString(policy);
        int updated = jdbc.sql("UPDATE srp_policy SET policy_json = ?, revision = revision + 1, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = ?")
                .params(text, tenant)
                .update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO srp_policy (tenant_id, policy_json) VALUES (?, ?)").params(tenant, text).update();
        }
    }
}
