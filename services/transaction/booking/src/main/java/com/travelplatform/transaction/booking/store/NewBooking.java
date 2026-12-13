package com.travelplatform.transaction.booking.store;

import java.math.BigDecimal;
import java.util.List;

/** A booking to store; {@code returnLeg} is null for a one-way trip. */
public record NewBooking(String id, String customerRef, String customerSegment, List<String> eligibleFareTypes,
                         String offerRef, String searchJson, BigDecimal expectedSell, long pointsRequested,
                         String paymentMethodType, String paymentToken, String travellersJson, String contactJson,
                         ReturnLeg returnLeg) {

    @Override
    public String toString() {
        return "NewBooking[" + id + "]";
    }
}
