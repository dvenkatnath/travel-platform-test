package com.travelplatform.tenantconfig.domain;

import static com.travelplatform.tenantconfig.domain.WidgetType.GREET;
import static com.travelplatform.tenantconfig.domain.WidgetType.SEARCH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LayoutTest {

    @Test
    void searchIsRequiredAndWidgetsAreUnique() {
        assertThat(Layout.of(SEARCH).widgets()).containsExactly(SEARCH);
        assertThatThrownBy(() -> Layout.of(GREET)).hasMessageContaining("SEARCH");
        assertThatThrownBy(() -> Layout.of(SEARCH, GREET, GREET)).hasMessageContaining("more than once");
    }

    @Test
    void everyThemePresetIsAValidDistinctLayout() {
        for (Theme theme : Theme.values()) {
            assertThat(theme.presetLayout().widgets()).contains(SEARCH);
        }
        assertThat(Theme.CLASSIC.presetLayout()).isNotEqualTo(Theme.PREMIUM.presetLayout());
        assertThat(Theme.PREMIUM.presetLayout()).isNotEqualTo(Theme.VIVID.presetLayout());
    }
}
