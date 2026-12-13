package com.travelplatform.model;

import java.util.Objects;

/** Price for all travellers on an offer, split the way Indian fare displays require. */
public record FareBreakdown(Money baseFare, Money taxes, Money supplierFees) {

    public FareBreakdown {
        Objects.requireNonNull(baseFare, "baseFare");
        Objects.requireNonNull(taxes, "taxes");
        Objects.requireNonNull(supplierFees, "supplierFees");
        if (baseFare.isNegative() || taxes.isNegative() || supplierFees.isNegative()) {
            throw new IllegalArgumentException("Fare components cannot be negative");
        }
        // Throws on mixed currencies.
        baseFare.plus(taxes).plus(supplierFees);
    }

    /** What the supplier charges us: our net cost before any markup or promotion. */
    public Money netTotal() {
        return baseFare.plus(taxes).plus(supplierFees);
    }
}
