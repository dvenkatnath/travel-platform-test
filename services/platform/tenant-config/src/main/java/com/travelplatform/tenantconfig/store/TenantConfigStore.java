package com.travelplatform.tenantconfig.store;

import com.travelplatform.tenantconfig.domain.BrandColor;
import com.travelplatform.tenantconfig.domain.Branding;
import com.travelplatform.tenantconfig.domain.PointsDisplay;
import com.travelplatform.tenantconfig.domain.Layout;
import com.travelplatform.tenantconfig.domain.LayoutVersion;
import com.travelplatform.tenantconfig.domain.Tenant;
import com.travelplatform.tenantconfig.domain.TenantKey;
import com.travelplatform.tenantconfig.domain.TenantStatus;
import com.travelplatform.tenantconfig.domain.Theme;
import com.travelplatform.tenantconfig.domain.WidgetType;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL access to the tenant configuration tables. No business rules here; see the domain package. */
@Repository
public class TenantConfigStore {

    private final JdbcClient jdbc;

    public TenantConfigStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Tenant> findTenants() {
        return jdbc.sql("SELECT id, display_name, status FROM tenant ORDER BY id")
                .query((rs, n) -> new Tenant(new TenantKey(rs.getString("id")), rs.getString("display_name"),
                        TenantStatus.valueOf(rs.getString("status"))))
                .list();
    }

    public Optional<Tenant> findTenant(TenantKey id) {
        return jdbc.sql("SELECT id, display_name, status FROM tenant WHERE id = ?")
                .param(id.value())
                .query((rs, n) -> new Tenant(id, rs.getString("display_name"), TenantStatus.valueOf(rs.getString("status"))))
                .optional();
    }

    public Optional<Branding> findBranding(TenantKey id) {
        return jdbc.sql("""
                SELECT theme, primary_color, accent_color, logo_url, heading_font, body_font, points_name, points_display, earn_percent
                FROM tenant_branding WHERE tenant_id = ?""")
                .param(id.value())
                .query((rs, n) -> new Branding(
                        Theme.valueOf(rs.getString("theme")),
                        new BrandColor(rs.getString("primary_color")),
                        new BrandColor(rs.getString("accent_color")),
                        rs.getString("logo_url"),
                        rs.getString("heading_font"),
                        rs.getString("body_font"),
                        rs.getString("points_name"),
                        new PointsDisplay(PointsDisplay.Mode.valueOf(rs.getString("points_display")), rs.getBigDecimal("earn_percent"))))
                .optional();
    }

    public void saveBranding(TenantKey id, Branding b) {
        int updated = jdbc.sql("""
                UPDATE tenant_branding
                SET theme = ?, primary_color = ?, accent_color = ?, logo_url = ?, heading_font = ?, body_font = ?,
                    points_name = ?, points_display = ?, earn_percent = ?, revision = revision + 1, updated_at = CURRENT_TIMESTAMP
                WHERE tenant_id = ?""")
                .params(b.theme().name(), b.primaryColor().hex(), b.accentColor().hex(), b.logoUrl(),
                        b.headingFont(), b.bodyFont(), b.pointsName(), b.pointsDisplay().mode().name(),
                        b.pointsDisplay().earnPercent(), id.value())
                .update();
        if (updated == 0) {
            jdbc.sql("""
                    INSERT INTO tenant_branding
                        (tenant_id, theme, primary_color, accent_color, logo_url, heading_font, body_font, points_name,
                         points_display, earn_percent)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                    .params(id.value(), b.theme().name(), b.primaryColor().hex(), b.accentColor().hex(), b.logoUrl(),
                            b.headingFont(), b.bodyFont(), b.pointsName(), b.pointsDisplay().mode().name(),
                            b.pointsDisplay().earnPercent())
                    .update();
        }
    }

    public List<LayoutVersion> findLayouts(TenantKey id) {
        Map<Integer, List<WidgetType>> widgets = new LinkedHashMap<>();
        jdbc.sql("SELECT version, widget FROM tenant_layout_widget WHERE tenant_id = ? ORDER BY version, position")
                .param(id.value())
                .query(rs -> {
                    widgets.computeIfAbsent(rs.getInt("version"), v -> new ArrayList<>())
                            .add(WidgetType.valueOf(rs.getString("widget")));
                });
        return jdbc.sql("SELECT version, active, note, created_at FROM tenant_layout WHERE tenant_id = ? ORDER BY version DESC")
                .param(id.value())
                .query((rs, n) -> {
                    int version = rs.getInt("version");
                    Timestamp created = rs.getTimestamp("created_at");
                    return new LayoutVersion(version, new Layout(widgets.getOrDefault(version, List.of())),
                            rs.getBoolean("active"), rs.getString("note"), created.toInstant());
                })
                .list();
    }

    public int nextLayoutVersion(TenantKey id) {
        Integer max = jdbc.sql("SELECT MAX(version) FROM tenant_layout WHERE tenant_id = ?")
                .param(id.value())
                .query(Integer.class)
                .optional()
                .orElse(null);
        return max == null ? 1 : max + 1;
    }

    public void insertLayout(TenantKey id, int version, Layout layout, String note) {
        jdbc.sql("INSERT INTO tenant_layout (tenant_id, version, active, note) VALUES (?, ?, FALSE, ?)")
                .params(id.value(), version, note)
                .update();
        List<WidgetType> widgets = layout.widgets();
        for (int position = 0; position < widgets.size(); position++) {
            jdbc.sql("INSERT INTO tenant_layout_widget (tenant_id, version, position, widget) VALUES (?, ?, ?, ?)")
                    .params(id.value(), version, position, widgets.get(position).name())
                    .update();
        }
    }

    /** Makes one version the active layout and every other version inactive. Returns false if it does not exist. */
    public boolean activateLayout(TenantKey id, int version) {
        boolean exists = jdbc.sql("SELECT COUNT(*) FROM tenant_layout WHERE tenant_id = ? AND version = ?")
                .params(id.value(), version)
                .query(Integer.class)
                .single() > 0;
        if (!exists) {
            return false;
        }
        jdbc.sql("UPDATE tenant_layout SET active = (version = ?) WHERE tenant_id = ?")
                .params(version, id.value())
                .update();
        return true;
    }
}
