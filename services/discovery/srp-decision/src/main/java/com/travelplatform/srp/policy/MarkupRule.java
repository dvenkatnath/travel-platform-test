package com.travelplatform.srp.policy;

import java.math.BigDecimal;
import java.util.Objects;

/** Markup on the net fare: {@code percent} of net plus {@code fixedInr} per booking. */
public record MarkupRule(String name, Match match, BigDecimal percent, BigDecimal fixedInr) {

    public MarkupRule {
        Objects.requireNonNull(name, "name");
        match = match == null ? Match.ANY : match;
        percent = percent == null ? BigDecimal.ZERO : percent;
        fixedInr = fixedInr == null ? BigDecimal.ZERO : fixedInr;
        if (percent.signum() < 0 || fixedInr.signum() < 0) {
            throw new IllegalArgumentException("Markup '" + name + "' cannot be negative");
        }
    }
}
