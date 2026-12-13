package com.travelplatform.transaction.booking.store;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** A booking as stored in the bank's database. JSON columns are kept as text. */
public record Booking(
        String id,
        String customerRef,
        String customerSegment,
        List<String> eligibleFareTypes,
        BookingStatus status,
        BookingStep step,
        String offerRef,
        String searchJson,
        BigDecimal expectedSell,
        String currency,
        long pointsRequested,
        String paymentMethodType,
        String paymentToken,
        String travellersJson,
        String contactJson,
        String supplierId,
        String offerId,
        String itineraryJson,
        String fareFamily,
        String fareType,
        String promotion,
        BigDecimal sell,
        BigDecimal net,
        BigDecimal margin,
        long pointsUsed,
        BigDecimal pointsValue,
        BigDecimal cardAmount,
        String holdId,
        String paymentId,
        String paymentLabel,
        String pnr,
        String supplierRef,
        FailureCode failureCode,
        String failureMessage,
        Instant createdAt,
        Instant updatedAt,
        ReturnLeg returnLeg) {

    public boolean roundTrip() {
        return returnLeg != null;
    }

    /** What the customer pays for the whole trip, once priced: both legs of a round trip. */
    public BigDecimal totalSell() {
        if (sell == null) {
            return null;
        }
        if (!roundTrip()) {
            return sell;
        }
        return returnLeg.sell() == null ? null : sell.add(returnLeg.sell());
    }

    public BigDecimal totalExpectedSell() {
        return roundTrip() ? expectedSell.add(returnLeg.expectedSell()) : expectedSell;
    }

    /** Fully ticketed: every leg has an airline reference. */
    public boolean ticketed() {
        return supplierRef != null && (!roundTrip() || returnLeg.supplierRef() != null);
    }

    @Override
    public String toString() {
        // Keep personal data and the payment token out of logs.
        return "Booking[" + id + ", " + status + ", " + step + "]";
    }
}
