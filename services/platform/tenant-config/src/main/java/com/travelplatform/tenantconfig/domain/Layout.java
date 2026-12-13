package com.travelplatform.tenantconfig.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Ordered widgets for a bank's home screen. Hiding a widget means leaving it out. */
public record Layout(List<WidgetType> widgets) {

    public Layout {
        Objects.requireNonNull(widgets, "widgets");
        widgets = List.copyOf(widgets);
        if (!widgets.contains(WidgetType.SEARCH)) {
            throw new InvalidConfigException("A layout must include the SEARCH widget");
        }
        Set<WidgetType> seen = new HashSet<>();
        for (WidgetType widget : widgets) {
            if (!seen.add(widget)) {
                throw new InvalidConfigException("Widget " + widget + " appears more than once");
            }
        }
    }

    public static Layout of(WidgetType... widgets) {
        return new Layout(List.of(widgets));
    }
}
