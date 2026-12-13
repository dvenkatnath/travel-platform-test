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
        Instant updatedAt) {

    @Override
    public String toString() {
        // Keep personal data and the payment token out of logs.
        return "Booking[" + id + ", " + status + ", " + step + "]";
    }
}
