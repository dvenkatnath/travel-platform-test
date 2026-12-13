package com.travelplatform.tenantconfig.domain;

import java.util.Objects;

/**
 * How a bank's customers see the product. Fonts are optional: when null the theme's default is
 * used, so changing theme also changes typography unless the bank chose its own.
 */
public record Branding(
        Theme theme,
        BrandColor primaryColor,
        BrandColor accentColor,
        String logoUrl,
        String headingFont,
        String bodyFont,
        String pointsName,
        PointsDisplay pointsDisplay) {

    /** White text sits on the primary colour in headers and buttons: WCAG AA for normal text. */
    public static final double MIN_PRIMARY_CONTRAST = 4.5;

    public Branding {
        Objects.requireNonNull(theme, "theme");
        Objects.requireNonNull(primaryColor, "primaryColor");
        Objects.requireNonNull(accentColor, "accentColor");
        if (primaryColor.contrastWithWhite() < MIN_PRIMARY_CONTRAST) {
            throw new InvalidConfigException(String.format(
                    "Primary colour %s is too light for white text (contrast %.2f, needs %.1f)",
                    primaryColor, primaryColor.contrastWithWhite(), MIN_PRIMARY_CONTRAST));
        }
        if (logoUrl != null && !(logoUrl.startsWith("https://") || logoUrl.startsWith("/assets/"))) {
            throw new InvalidConfigException("Logo must be an https:// URL or an /assets/ path");
        }
        Fonts.requireAvailable(headingFont, "Heading font");
        Fonts.requireAvailable(bodyFont, "Body font");
        if (pointsName == null || pointsName.isBlank() || pointsName.length() > 40) {
            throw new InvalidConfigException("Points name must be 1 to 40 characters");
        }
        if (pointsDisplay == null) {
            pointsDisplay = PointsDisplay.DEFAULT;
        }
    }

    public String effectiveHeadingFont() {
        return headingFont != null ? headingFont : theme.defaultHeadingFont();
    }

    public String effectiveBodyFont() {
        return bodyFont != null ? bodyFont : theme.defaultBodyFont();
    }

    public Branding withTheme(Theme newTheme) {
        return new Branding(newTheme, primaryColor, accentColor, logoUrl, headingFont, bodyFont, pointsName, pointsDisplay);
    }
}
