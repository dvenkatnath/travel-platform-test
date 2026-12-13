package com.travelplatform.tenantconfig.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * How fares talk about the bank's points: as money off the fare (what the customer's balance is
 * worth against it) or as points earned on the booking. The rupee value of a point is the
 * bank's own, from its loyalty system; this only says how to present it.
 *
 * @param earnPercent share of the fare given back as points, in rupees, when the mode is EARN:
 *                    points earned = fare x earnPercent / 100 / rupees per point
 */
public record PointsDisplay(Mode mode, BigDecimal earnPercent) {

    public enum Mode { OFF_FARE, EARN }

    public static final BigDecimal MAX_EARN_PERCENT = new BigDecimal("20");

    public static final PointsDisplay DEFAULT = new PointsDisplay(Mode.OFF_FARE, new BigDecimal("2.00"));

    public PointsDisplay {
        Objects.requireNonNull(mode, "mode");
        if (earnPercent == null || earnPercent.signum() <= 0 || earnPercent.compareTo(MAX_EARN_PERCENT) > 0) {
            throw new InvalidConfigException("Earn rate must be more than 0% and at most 20% of the fare");
        }
        if (earnPercent.scale() > 2) {
            throw new InvalidConfigException("Earn rate can have at most two decimal places");
        }
    }
}
