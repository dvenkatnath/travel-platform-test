package com.travelplatform.tenantconfig.domain;

import com.travelplatform.tenantconfig.store.TenantConfigStore;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases behind the console (change look and layout) and the customer BFF (read experience). */
@Service
public class TenantConfigService {

    private final TenantConfigStore store;

    public TenantConfigService(TenantConfigStore store) {
        this.store = store;
    }

    public List<Tenant> tenants() {
        return store.findTenants();
    }

    public Tenant tenant(TenantKey id) {
        return store.findTenant(id).orElseThrow(() -> new TenantNotFoundException("Tenant " + id));
    }

    public Branding branding(TenantKey id) {
        tenant(id);
        return store.findBranding(id).orElseThrow(() -> new TenantNotFoundException("Branding for " + id));
    }

    /** What a customer sees. Suspended banks are reported as not found so nothing renders. */
    @Transactional(readOnly = true)
    public Experience experience(TenantKey id) {
        Tenant tenant = tenant(id);
        if (tenant.status() != TenantStatus.ACTIVE) {
            throw new TenantNotFoundException("Tenant " + id);
        }
        return new Experience(tenant, branding(id), activeLayout(id));
    }

    @Transactional
    public Branding updateBranding(TenantKey id, Branding branding) {
        tenant(id);
        store.saveBranding(id, branding);
        return branding;
    }

    /**
     * Switches theme in one call. With {@code applyPresetLayout} the theme's preset layout is
     * published and activated as a new version, so the old layout stays available for rollback.
     */
    @Transactional
    public Experience switchTheme(TenantKey id, Theme theme, boolean applyPresetLayout) {
        Branding updated = branding(id).withTheme(theme);
        store.saveBranding(id, updated);
        if (applyPresetLayout) {
            publishLayout(id, theme.presetLayout(), theme.name().charAt(0) + theme.name().substring(1).toLowerCase() + " preset", true);
        }
        return experience(id);
    }

    public List<LayoutVersion> layouts(TenantKey id) {
        tenant(id);
        return store.findLayouts(id);
    }

    public LayoutVersion activeLayout(TenantKey id) {
        return layouts(id).stream()
                .filter(LayoutVersion::active)
                .findFirst()
                .orElseThrow(() -> new TenantNotFoundException("Active layout for " + id));
    }

    @Transactional
    public LayoutVersion publishLayout(TenantKey id, Layout layout, String note, boolean activate) {
        tenant(id);
        if (note != null && note.length() > 200) {
            throw new InvalidConfigException("Note must be at most 200 characters");
        }
        int version = store.nextLayoutVersion(id);
        store.insertLayout(id, version, layout, note);
        if (activate) {
            store.activateLayout(id, version);
        }
        return findVersion(id, version);
    }

    /** Makes an existing version live again: the rollback path. */
    @Transactional
    public LayoutVersion activateLayout(TenantKey id, int version) {
        tenant(id);
        if (!store.activateLayout(id, version)) {
            throw new TenantNotFoundException("Layout version " + version + " for " + id);
        }
        return findVersion(id, version);
    }

    private LayoutVersion findVersion(TenantKey id, int version) {
        return store.findLayouts(id).stream()
                .filter(v -> v.version() == version)
                .findFirst()
                .orElseThrow(() -> new TenantNotFoundException("Layout version " + version + " for " + id));
    }
}
