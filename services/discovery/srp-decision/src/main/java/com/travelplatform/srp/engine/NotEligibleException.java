package com.travelplatform.srp.engine;

import com.travelplatform.model.FareType;

/** The customer chose a special fare the bank has not confirmed they qualify for. */
public class NotEligibleException extends RuntimeException {
    public NotEligibleException(FareType fareType) {
        super("Customer is not eligible for " + fareType);
    }
}
