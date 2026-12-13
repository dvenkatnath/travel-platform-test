package com.travelplatform.tenantconfig.api;

import com.travelplatform.tenantconfig.domain.BrandColor;
import com.travelplatform.tenantconfig.domain.Branding;
import com.travelplatform.tenantconfig.domain.PointsDisplay;
import com.travelplatform.tenantconfig.domain.Theme;
import com.travelplatform.tenantconfig.domain.WidgetType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

final class Requests {

    record BrandingRequest(@NotNull Theme theme, @NotNull String primaryColor, @NotNull String accentColor,
                           String logoUrl, String headingFont, String bodyFont, @NotNull String pointsName,
                           PointsDisplayRequest pointsDisplay) {
        Branding toDomain() {
            return new Branding(theme, new BrandColor(primaryColor), new BrandColor(accentColor), logoUrl,
                    headingFont, bodyFont, pointsName, pointsDisplay == null ? null : pointsDisplay.toDomain());
        }
    }

    /** Leaving it out keeps the default (money off the fare, 2% earn rate). */
    record PointsDisplayRequest(@NotNull PointsDisplay.Mode mode, @NotNull BigDecimal earnPercent) {
        PointsDisplay toDomain() {
            return new PointsDisplay(mode, earnPercent);
        }
    }

    record ThemeRequest(@NotNull Theme theme, boolean applyPresetLayout) {}

    record LayoutRequest(@NotEmpty List<WidgetType> widgets, String note, Boolean activate) {
        boolean activateOrDefault() {
            return activate == null || activate;
        }
    }

    private Requests() {}
}
