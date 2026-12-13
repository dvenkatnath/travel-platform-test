package com.travelplatform.transaction.booking.saga;

/** The business outcome of one saga step. Technical failures are exceptions instead, and retried. */
public record StepResult(boolean ok, String failureCode, String detail) {

    public static StepResult success() {
        return new StepResult(true, null, null);
    }

    public static StepResult failed(com.travelplatform.transaction.booking.store.FailureCode code, String detail) {
        return new StepResult(false, code.name(), detail);
    }
}
