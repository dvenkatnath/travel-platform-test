package com.travelplatform.transaction.booking.store;

import java.math.BigDecimal;

/**
 * The return flight of a round trip. The customer picks it from a second search (the outbound
 * search reversed, on the return date); it is priced and ticketed alongside the outbound leg and
 * paid for in the same payment.
 */
public record ReturnLeg(
        String offerRef,
        String searchJson,
        BigDecimal expectedSell,
        String supplierId,
        String offerId,
        String itineraryJson,
        String fareFamily,
        String fareType,
        String promotion,
        BigDecimal sell,
        BigDecimal net,
        BigDecimal margin,
        String pnr,
        String supplierRef) {

    /** What the customer asked for, before the leg is priced. */
    public static ReturnLeg requested(String offerRef, String searchJson, BigDecimal expectedSell) {
        return new ReturnLeg(offerRef, searchJson, expectedSell, null, null, null, null, null, null, null, null, null, null, null);
    }
}
