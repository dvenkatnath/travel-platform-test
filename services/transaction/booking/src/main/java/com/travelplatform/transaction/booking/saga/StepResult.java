package com.travelplatform.transaction.booking.saga;

/**
 * The business outcome of one saga step. Technical failures are exceptions instead, and retried.
 *
 * @param pending the step is waiting on someone else (the airline is still ticketing); the saga
 *                waits and runs it again, and must not undo anything meanwhile
 */
public record StepResult(boolean ok, boolean pending, String failureCode, String detail) {

    public static StepResult success() {
        return new StepResult(true, false, null, null);
    }

    public static StepResult failed(com.travelplatform.transaction.booking.store.FailureCode code, String detail) {
        return new StepResult(false, false, code.name(), detail);
    }

    public static StepResult pending(String detail) {
        return new StepResult(false, true, null, detail);
    }
}
