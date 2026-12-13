package com.travelplatform.tenantconfig.domain;

import java.util.Set;

/** Fonts the front end ships with. Bank-uploaded WOFF2 fonts come later via the asset service. */
public final class Fonts {

    public static final Set<String> AVAILABLE = Set.of(
            "Figtree", "Instrument Serif", "DM Sans", "Bricolage Grotesque", "Plus Jakarta Sans",
            "DM Serif Display", "Playfair Display", "Lora", "Inter", "Poppins", "Mukta");

    private Fonts() {}

    static void requireAvailable(String font, String field) {
        if (font != null && !AVAILABLE.contains(font)) {
            throw new InvalidConfigException(field + " '" + font + "' is not available; choose one of " + AVAILABLE);
        }
    }
}
