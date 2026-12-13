package com.travelplatform.srp.policy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * A discount shown on matching fares.
 *
 * @param fundedBy who pays for it. A bank-funded promotion (for example a card offer) does not
 *                 reduce our margin; a platform-funded one does, and is capped by the margin floor.
 */
public record Promotion(String id, String label, Match match, BigDecimal percentOff, BigDecimal fixedOffInr,
                        BigDecimal maxOffInr, LocalDate validFrom, LocalDate validTo, FundedBy fundedBy) {

    public enum FundedBy { BANK, PLATFORM }

    public Promotion {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(label, "label");
        match = match == null ? Match.ANY : match;
        percentOff = percentOff == null ? BigDecimal.ZERO : percentOff;
        fixedOffInr = fixedOffInr == null ? BigDecimal.ZERO : fixedOffInr;
        fundedBy = fundedBy == null ? FundedBy.PLATFORM : fundedBy;
        if (percentOff.signum() < 0 || fixedOffInr.signum() < 0) {
            throw new IllegalArgumentException("Promotion '" + id + "' cannot be negative");
        }
        if (validFrom != null && validTo != null && validTo.isBefore(validFrom)) {
            throw new IllegalArgumentException("Promotion '" + id + "' ends before it starts");
        }
    }

    public boolean liveOn(LocalDate day) {
        return (validFrom == null || !day.isBefore(validFrom)) && (validTo == null || !day.isAfter(validTo));
    }
}
