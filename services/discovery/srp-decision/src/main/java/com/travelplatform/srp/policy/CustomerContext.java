package com.travelplatform.srp.policy;

import com.travelplatform.model.FareType;
import java.util.Set;

/**
 * Who is searching, as the bank told us at SSO hand-off: the bank's customer tier and which
 * special fares the customer is eligible for (from date of birth, a student flag, a defence
 * account and so on). Special fares are only ever shown to eligible customers.
 */
public record CustomerContext(String segment, Set<FareType> eligibleFareTypes) {

    public CustomerContext {
        segment = segment == null ? "STANDARD" : segment;
        eligibleFareTypes = eligibleFareTypes == null ? Set.of() : Set.copyOf(eligibleFareTypes);
    }

    public static CustomerContext standard() {
        return new CustomerContext("STANDARD", Set.of());
    }

    public boolean mayBuy(FareType fareType) {
        return fareType == FareType.PUBLISHED || eligibleFareTypes.contains(fareType);
    }
}
