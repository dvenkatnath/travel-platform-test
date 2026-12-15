package com.travelplatform.tenantconfig.access;

import com.travelplatform.tenantconfig.domain.TenantKey;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL for console users and sign-in policies. No rules here; see {@link AccessService}. */
@Repository
public class AccessStore {

    private final JdbcClient jdbc;

    public AccessStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<ConsoleUser> users(TenantKey tenant) {
        return jdbc.sql("SELECT * FROM console_user WHERE tenant_id = ? ORDER BY status = 'DISABLED', name")
                .param(tenant.value()).query(AccessStore::map).list();
    }

    public Optional<ConsoleUser> user(TenantKey tenant, String id) {
        return jdbc.sql("SELECT * FROM console_user WHERE tenant_id = ? AND id = ?")
                .param(tenant.value()).param(id).query(AccessStore::map).optional();
    }

    public boolean emailTaken(TenantKey tenant, String email) {
        return jdbc.sql("SELECT COUNT(*) FROM console_user WHERE tenant_id = ? AND email = ?")
                .param(tenant.value()).param(email).query(Long.class).single() > 0;
    }

    public void insert(TenantKey tenant, ConsoleUser u) {
        jdbc.sql("""
                INSERT INTO console_user (tenant_id, id, name, email, title, roles, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(tenant.value(), u.id(), u.name(), u.email(), u.title(), roles(u.roles()), u.status().name(),
                        Timestamp.from(u.createdAt()))
                .update();
    }

    public void update(TenantKey tenant, ConsoleUser u) {
        jdbc.sql("UPDATE console_user SET title = ?, roles = ?, status = ? WHERE tenant_id = ? AND id = ?")
                .params(u.title(), roles(u.roles()), u.status().name(), tenant.value(), u.id())
                .update();
    }

    public void signedIn(TenantKey tenant, String id, Instant at) {
        jdbc.sql("""
                UPDATE console_user SET last_sign_in_at = ?, status = CASE WHEN status = 'INVITED' THEN 'ACTIVE' ELSE status END
                WHERE tenant_id = ? AND id = ?""")
                .params(Timestamp.from(at), tenant.value(), id)
                .update();
    }

    public Optional<SignInPolicy> policy(TenantKey tenant) {
        return jdbc.sql("SELECT session_hours, mfa_required, email_domain FROM console_sign_in_policy WHERE tenant_id = ?")
                .param(tenant.value())
                .query((rs, n) -> new SignInPolicy(rs.getInt("session_hours"), rs.getBoolean("mfa_required"), rs.getString("email_domain")))
                .optional();
    }

    public void savePolicy(TenantKey tenant, SignInPolicy p) {
        int updated = jdbc.sql("UPDATE console_sign_in_policy SET session_hours = ?, mfa_required = ?, email_domain = ? WHERE tenant_id = ?")
                .params(p.sessionHours(), p.mfaRequired(), p.emailDomain(), tenant.value())
                .update();
        if (updated == 0) {
            jdbc.sql("INSERT INTO console_sign_in_policy (tenant_id, session_hours, mfa_required, email_domain) VALUES (?, ?, ?, ?)")
                    .params(tenant.value(), p.sessionHours(), p.mfaRequired(), p.emailDomain())
                    .update();
        }
    }

    private static String roles(Set<ConsoleRole> roles) {
        return roles.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    private static ConsoleUser map(ResultSet rs, int row) throws SQLException {
        String roles = rs.getString("roles");
        Set<ConsoleRole> set = EnumSet.noneOf(ConsoleRole.class);
        if (roles != null && !roles.isBlank()) {
            Arrays.stream(roles.split(",")).map(ConsoleRole::valueOf).forEach(set::add);
        }
        Timestamp last = rs.getTimestamp("last_sign_in_at");
        return new ConsoleUser(rs.getString("id"), rs.getString("name"), rs.getString("email"), rs.getString("title"), set,
                UserStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
                last == null ? null : last.toInstant());
    }
}
