package com.travelplatform.srp.policy;

import com.travelplatform.model.FareType;

/**
 * Which offers a rule applies to. A null field matches anything, so an all-null match applies
 * to every offer.
 */
public record Match(String origin, String destination, String carrier, FareType fareType, String segment) {

    public static final Match ANY = new Match(null, null, null, null, null);

    public boolean matches(String offerOrigin, String offerDestination, String offerCarrier, FareType offerFareType,
                           String customerSegment) {
        return (origin == null || origin.equals(offerOrigin))
                && (destination == null || destination.equals(offerDestination))
                && (carrier == null || carrier.equals(offerCarrier))
                && (fareType == null || fareType == offerFareType)
                && (segment == null || segment.equals(customerSegment));
    }
}
