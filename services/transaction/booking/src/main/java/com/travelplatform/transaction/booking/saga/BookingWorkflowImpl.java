package com.travelplatform.transaction.booking.saga;

import com.travelplatform.transaction.booking.store.FailureCode;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.failure.ActivityFailure;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import java.time.Duration;

/**
 * The booking saga.
 *
 * <pre>
 * check price -> hold points -> authorise payment -> ticket with airline -> capture -> commit points -> confirmed
 *                  release <-------- void <------------ cancel           (undo, newest first, on any failure before ticketing)
 * </pre>
 *
 * Steps before ticketing retry a few times and are undone on failure. Ticketing is the pivot:
 * after the airline confirms, capture and commit are retried until they succeed rather than
 * undoing a real ticket, and an operator is alerted if they keep failing.
 */
public class BookingWorkflowImpl implements BookingWorkflow {

    /** Steps that may fail: a few quick retries, then the booking is undone. */
    private final BookingActivities steps = Workflow.newActivityStub(BookingActivities.class, ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(45))
            .setRetryOptions(RetryOptions.newBuilder()
                    .setInitialInterval(Duration.ofSeconds(1))
                    .setBackoffCoefficient(2)
                    .setMaximumAttempts(4)
                    .build())
            .build());

    /** Steps that must happen (after ticketing, and undo steps): retried for up to a day. */
    private final BookingActivities mustSucceed = Workflow.newActivityStub(BookingActivities.class, ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(45))
            .setScheduleToCloseTimeout(Duration.ofDays(1))
            .setRetryOptions(RetryOptions.newBuilder()
                    .setInitialInterval(Duration.ofSeconds(1))
                    .setBackoffCoefficient(2)
                    .setMaximumInterval(Duration.ofMinutes(5))
                    .build())
            .build());

    @Override
    public String book(String tenant, String bookingId) {
        Saga undo = new Saga(new Saga.Options.Builder().setContinueWithError(true).build());
        try {
            StepResult price = steps.checkPrice(tenant, bookingId);
            if (!price.ok()) {
                return fail(undo, tenant, bookingId, price.failureCode(), price.detail());
            }

            // Each undo is registered before its step: if the step's answer is lost, the undo
            // still runs, and it does nothing when the step left nothing behind.
            undo.addCompensation(mustSucceed::releasePoints, tenant, bookingId);
            StepResult points = steps.holdPoints(tenant, bookingId);
            if (!points.ok()) {
                return fail(undo, tenant, bookingId, points.failureCode(), points.detail());
            }

            undo.addCompensation(mustSucceed::voidPayment, tenant, bookingId);
            StepResult payment = steps.authorizePayment(tenant, bookingId);
            if (!payment.ok()) {
                return fail(undo, tenant, bookingId, payment.failureCode(), payment.detail());
            }

            undo.addCompensation(mustSucceed::cancelTicket, tenant, bookingId);
            StepResult ticket = steps.ticket(tenant, bookingId);
            if (!ticket.ok()) {
                return fail(undo, tenant, bookingId, ticket.failureCode(), ticket.detail());
            }
        } catch (ActivityFailure e) {
            return fail(undo, tenant, bookingId, FailureCode.TECHNICAL.name(), rootMessage(e));
        }

        mustSucceed.capturePayment(tenant, bookingId);
        mustSucceed.commitPoints(tenant, bookingId);
        mustSucceed.markConfirmed(tenant, bookingId);
        return "CONFIRMED";
    }

    private String fail(Saga undo, String tenant, String bookingId, String code, String detail) {
        undo.compensate();
        mustSucceed.markFailed(tenant, bookingId, code, detail);
        return "FAILED";
    }

    private static String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage();
    }
}
