package com.travelplatform.tenantconfig.api;

import com.travelplatform.tenantconfig.domain.Branding;
import com.travelplatform.tenantconfig.domain.Experience;
import com.travelplatform.tenantconfig.domain.LayoutVersion;
import com.travelplatform.tenantconfig.domain.Tenant;
import com.travelplatform.tenantconfig.domain.Theme;
import com.travelplatform.tenantconfig.domain.WidgetType;
import java.time.Instant;
import java.util.List;

/** JSON shapes of the API. Kept apart from the domain so the domain can change without breaking clients. */
final class Views {

    record TenantView(String id, String displayName, String status) {
        static TenantView of(Tenant t) {
            return new TenantView(t.id().value(), t.displayName(), t.status().name());
        }
    }

    record FontsView(String heading, String body) {}

    record BrandingView(Theme theme, String primaryColor, String accentColor, String logoUrl,
                        String headingFont, String bodyFont, FontsView effectiveFonts, String pointsName,
                        PointsDisplayView pointsDisplay) {
        static BrandingView of(Branding b) {
            return new BrandingView(b.theme(), b.primaryColor().hex(), b.accentColor().hex(), b.logoUrl(),
                    b.headingFont(), b.bodyFont(), new FontsView(b.effectiveHeadingFont(), b.effectiveBodyFont()),
                    b.pointsName(), new PointsDisplayView(b.pointsDisplay().mode().name(),
                            b.pointsDisplay().earnPercent().stripTrailingZeros().toPlainString()));
        }
    }

    /** {@code earnPercent} is a decimal string, like the loyalty service's rupeesPerPoint. */
    record PointsDisplayView(String mode, String earnPercent) {}

    record LayoutView(int version, List<WidgetType> widgets, boolean active, String note, Instant createdAt) {
        static LayoutView of(LayoutVersion v) {
            return new LayoutView(v.version(), v.layout().widgets(), v.active(), v.note(), v.createdAt());
        }
    }

    record ExperienceView(TenantView tenant, BrandingView branding, LayoutView layout) {
        static ExperienceView of(Experience e) {
            return new ExperienceView(TenantView.of(e.tenant()), BrandingView.of(e.branding()), LayoutView.of(e.layout()));
        }
    }

    private Views() {}
}
