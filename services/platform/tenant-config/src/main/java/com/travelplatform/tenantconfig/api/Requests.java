package com.travelplatform.tenantconfig.api;

import com.travelplatform.tenantconfig.domain.BrandColor;
import com.travelplatform.tenantconfig.domain.Branding;
import com.travelplatform.tenantconfig.domain.Theme;
import com.travelplatform.tenantconfig.domain.WidgetType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

final class Requests {

    record BrandingRequest(@NotNull Theme theme, @NotNull String primaryColor, @NotNull String accentColor,
                           String logoUrl, String headingFont, String bodyFont, @NotNull String pointsName) {
        Branding toDomain() {
            return new Branding(theme, new BrandColor(primaryColor), new BrandColor(accentColor), logoUrl,
                    headingFont, bodyFont, pointsName);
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
