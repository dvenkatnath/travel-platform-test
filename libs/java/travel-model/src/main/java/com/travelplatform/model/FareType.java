package com.travelplatform.model;

/**
 * Who a fare is sold to. Indian carriers file special fares for customer types, and the SRP
 * intelligence layer only shows them to eligible customers.
 */
public enum FareType {
    PUBLISHED,
    CORPORATE,
    SME,
    STUDENT,
    SENIOR_CITIZEN,
    ARMED_FORCES,
    DOCTORS_AND_NURSES;

    /** True for fares that need proof of eligibility at check-in. */
    public boolean requiresEligibility() {
        return this != PUBLISHED;
    }
}
