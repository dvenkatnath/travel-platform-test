package com.travelplatform.transaction.booking.saga;

import io.temporal.activity.ActivityInterface;

/**
 * The saga's steps. Each takes only the tenant and booking id: the details, including personal
 * data, are read from the bank's own database, so none of it is copied into Temporal's history.
 * Every step is idempotent (it uses the booking id as the idempotency key downstream).
 */
@ActivityInterface
public interface BookingActivities {

    /** Re-prices the chosen fare; fails if it is gone or no longer at the price the customer saw. */
    StepResult checkPrice(String tenant, String bookingId);

    StepResult holdPoints(String tenant, String bookingId);

    StepResult authorizePayment(String tenant, String bookingId);

    /**
     * The point of no return: once the airline confirms, the remaining steps must succeed.
     * Answers pending while the airline has the booking but has not ticketed it; run it again
     * later and it checks on the same booking instead of booking again.
     */
    StepResult ticket(String tenant, String bookingId);

    /** Ticketing has not settled within the saga's longest wait: raise it with operations. */
    void markNeedsAttention(String tenant, String bookingId);

    void capturePayment(String tenant, String bookingId);

    void commitPoints(String tenant, String bookingId);

    void markConfirmed(String tenant, String bookingId);

    void releasePoints(String tenant, String bookingId);

    void voidPayment(String tenant, String bookingId);

    void cancelTicket(String tenant, String bookingId);

    void markFailed(String tenant, String bookingId, String failureCode, String detail);
}
