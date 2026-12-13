package com.travelplatform.tenantconfig.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** A brand colour as #RRGGBB, with the WCAG contrast maths the console uses to protect readability. */
public record BrandColor(String hex) {

    private static final Pattern HEX = Pattern.compile("#[0-9A-F]{6}");

    public BrandColor {
        hex = hex == null ? null : hex.trim().toUpperCase(Locale.ROOT);
        if (hex == null || !HEX.matcher(hex).matches()) {
            throw new InvalidConfigException("Colour must look like #1A2B3C, got " + hex);
        }
    }

    /** WCAG 2.x contrast ratio between this colour and white, from 1 to 21. */
    public double contrastWithWhite() {
        return 1.05 / (relativeLuminance() + 0.05);
    }

    private double relativeLuminance() {
        int rgb = Integer.parseInt(hex.substring(1), 16);
        return 0.2126 * channel(rgb >> 16) + 0.7152 * channel(rgb >> 8) + 0.0722 * channel(rgb);
    }

    private static double channel(int value) {
        double c = (value & 0xFF) / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    @Override
    public String toString() {
        return hex;
    }
}
