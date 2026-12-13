package com.travelplatform.tenantconfig.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class BrandingTest {

    private Branding branding(String primary, String headingFont) {
        return new Branding(Theme.CLASSIC, new BrandColor(primary), new BrandColor("#F59E0B"),
                "/assets/demo/aurora/logo.svg", headingFont, null, "Aurora Stars", null);
    }

    @Test
    void fontsFallBackToTheThemeDefaults() {
        Branding b = branding("#1D4ED8", null);
        assertThat(b.effectiveHeadingFont()).isEqualTo("Figtree");
        assertThat(b.withTheme(Theme.PREMIUM).effectiveHeadingFont()).isEqualTo("Instrument Serif");
        assertThat(branding("#1D4ED8", "Lora").withTheme(Theme.VIVID).effectiveHeadingFont()).isEqualTo("Lora");
    }

    @Test
    void primaryColourMustKeepWhiteTextReadable() {
        assertThat(new BrandColor("#1D4ED8").contrastWithWhite()).isGreaterThan(4.5);
        assertThatThrownBy(() -> branding("#EA580C", null)).hasMessageContaining("too light for white text");
        assertThatThrownBy(() -> branding("#FFFF00", null)).isInstanceOf(InvalidConfigException.class);
    }

    @Test
    void rejectsBadInput() {
        assertThatThrownBy(() -> new BrandColor("blue")).hasMessageContaining("#1A2B3C");
        assertThatThrownBy(() -> branding("#1D4ED8", "Comic Sans")).hasMessageContaining("not available");
        assertThatThrownBy(() -> new Branding(Theme.CLASSIC, new BrandColor("#1D4ED8"), new BrandColor("#F59E0B"),
                "http://evil.example/logo.png", null, null, "Stars", null)).hasMessageContaining("Logo");
        assertThat(new BrandColor("#1d4ed8").hex()).isEqualTo("#1D4ED8");
    }

    @Test
    void pointsShowAsMoneyOffUnlessTheBankChoosesEarn() {
        assertThat(branding("#1D4ED8", null).pointsDisplay()).isEqualTo(PointsDisplay.DEFAULT);
        assertThat(new PointsDisplay(PointsDisplay.Mode.EARN, new java.math.BigDecimal("3.5")).earnPercent()).isEqualByComparingTo("3.5");
        assertThatThrownBy(() -> new PointsDisplay(PointsDisplay.Mode.EARN, java.math.BigDecimal.ZERO)).hasMessageContaining("Earn rate");
        assertThatThrownBy(() -> new PointsDisplay(PointsDisplay.Mode.EARN, new java.math.BigDecimal("25"))).hasMessageContaining("20%");
    }
}
