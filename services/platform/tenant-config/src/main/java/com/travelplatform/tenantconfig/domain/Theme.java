package com.travelplatform.tenantconfig.domain;

import static com.travelplatform.tenantconfig.domain.WidgetType.BALANCE;
import static com.travelplatform.tenantconfig.domain.WidgetType.GREET;
import static com.travelplatform.tenantconfig.domain.WidgetType.OFFER;
import static com.travelplatform.tenantconfig.domain.WidgetType.SEARCH;
import static com.travelplatform.tenantconfig.domain.WidgetType.TABS;
import static com.travelplatform.tenantconfig.domain.WidgetType.TRIPS;
import static com.travelplatform.tenantconfig.domain.WidgetType.TRUST;

/**
 * The three approved themes. A theme sets layout and feel; the bank's brand (colours, logo,
 * points name) is applied on top. Default fonts and preset layouts follow the approved designs.
 */
public enum Theme {
    /** Light cards under a solid brand header. */
    CLASSIC("Figtree", "Figtree", Layout.of(GREET, TABS, SEARCH, BALANCE, OFFER, TRIPS, TRUST)),
    /** Dark, serif headings, list rows. */
    PREMIUM("Instrument Serif", "DM Sans", Layout.of(GREET, BALANCE, SEARCH, TRIPS, OFFER, TRUST)),
    /** White, rounded pills, bold tiles. */
    VIVID("Bricolage Grotesque", "Plus Jakarta Sans", Layout.of(GREET, SEARCH, OFFER, BALANCE, TABS, TRIPS, TRUST));

    private final String defaultHeadingFont;
    private final String defaultBodyFont;
    private final Layout presetLayout;

    Theme(String defaultHeadingFont, String defaultBodyFont, Layout presetLayout) {
        this.defaultHeadingFont = defaultHeadingFont;
        this.defaultBodyFont = defaultBodyFont;
        this.presetLayout = presetLayout;
    }

    public String defaultHeadingFont() { return defaultHeadingFont; }
    public String defaultBodyFont() { return defaultBodyFont; }
    public Layout presetLayout() { return presetLayout; }
}
