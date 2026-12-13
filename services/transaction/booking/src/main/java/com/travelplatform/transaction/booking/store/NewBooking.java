package com.travelplatform.transaction.booking.store;

import java.math.BigDecimal;
import java.util.List;

public record NewBooking(String id, String customerRef, String customerSegment, List<String> eligibleFareTypes,
                         String offerRef, String searchJson, BigDecimal expectedSell, long pointsRequested,
                         String paymentMethodType, String paymentToken, String travellersJson, String contactJson) {

    @Override
    public String toString() {
        return "NewBooking[" + id + "]";
    }
}
