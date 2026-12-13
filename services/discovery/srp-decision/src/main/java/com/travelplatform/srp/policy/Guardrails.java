package com.travelplatform.srp.policy;

import java.math.BigDecimal;

/**
 * Limits no rule can break.
 *
 * @param minMarginInr            platform-funded promotions stop at this margin per booking
 * @param maxMarkupPercent        markup is capped at this share of the net fare
 * @param maxTopPickPremiumPercent the Recommended top pick is never dearer than the cheapest
 *                                 option by more than this, so ranking cannot steer customers to
 *                                 a much pricier fare (consumer-protection rules on dark patterns)
 */
public record Guardrails(BigDecimal minMarginInr, BigDecimal maxMarkupPercent, BigDecimal maxTopPickPremiumPercent) {

    public Guardrails {
        minMarginInr = minMarginInr == null ? BigDecimal.ZERO : minMarginInr;
        maxMarkupPercent = maxMarkupPercent == null ? new BigDecimal("10") : maxMarkupPercent;
        maxTopPickPremiumPercent = maxTopPickPremiumPercent == null ? new BigDecimal("10") : maxTopPickPremiumPercent;
    }
}
