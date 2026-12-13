package com.travelplatform.loyalty;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * A bank's points programme as customers see it.
 *
 * @param rupeesPerPoint what one point is worth when spent on travel, set by the bank
 * @param minRedeem      smallest number of points a customer may spend in one booking
 */
public record LoyaltyProgramme(String pointsName, BigDecimal rupeesPerPoint, long minRedeem) {

    public LoyaltyProgramme {
        Objects.requireNonNull(pointsName, "pointsName");
        if (rupeesPerPoint == null || rupeesPerPoint.signum() <= 0) {
            throw new IllegalArgumentException("rupeesPerPoint must be positive");
        }
        if (minRedeem < 0) {
            throw new IllegalArgumentException("minRedeem must not be negative");
        }
    }

    /** Rupee value of points, rounded down to whole rupees so points never over-pay. */
    public BigDecimal valueOf(long points) {
        return rupeesPerPoint.multiply(BigDecimal.valueOf(points)).setScale(0, RoundingMode.DOWN);
    }

    /** Points needed to cover a rupee amount, rounded up. */
    public long pointsFor(BigDecimal rupees) {
        return rupees.divide(rupeesPerPoint, 0, RoundingMode.CEILING).longValueExact();
    }
}
