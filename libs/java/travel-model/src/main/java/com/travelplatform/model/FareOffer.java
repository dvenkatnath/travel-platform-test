package com.travelplatform.model;

import java.time.Instant;
import java.util.Objects;

/**
 * One bookable price from one supplier for one journey. Connectors produce these; the SRP
 * intelligence layer ranks, marks up and filters them before a customer sees anything.
 *
 * @param offerId      the supplier's own reference, needed again to re-price and book
 * @param fareFamily   the airline's brand name for the fare, such as "Saver" or "Flexi"
 * @param seatsLeft    seats left at this price, or -1 when the supplier does not say
 * @param expiresAt    after this instant the offer must be re-priced before booking
 */
public record FareOffer(
        SupplierId supplierId,
        String offerId,
        Itinerary itinerary,
        CabinClass cabin,
        FareType fareType,
        String fareFamily,
        FareBreakdown price,
        boolean refundable,
        int checkedBaggageKg,
        int seatsLeft,
        Instant expiresAt) {

    public FareOffer {
        Objects.requireNonNull(supplierId, "supplierId");
        Objects.requireNonNull(itinerary, "itinerary");
        Objects.requireNonNull(cabin, "cabin");
        Objects.requireNonNull(fareType, "fareType");
        Objects.requireNonNull(price, "price");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (offerId == null || offerId.isBlank()) throw new IllegalArgumentException("offerId is required");
        if (fareFamily == null || fareFamily.isBlank()) throw new IllegalArgumentException("fareFamily is required");
        if (checkedBaggageKg < 0) throw new IllegalArgumentException("checkedBaggageKg cannot be negative");
        if (seatsLeft < -1) throw new IllegalArgumentException("seatsLeft must be -1 (unknown) or more");
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }
}
