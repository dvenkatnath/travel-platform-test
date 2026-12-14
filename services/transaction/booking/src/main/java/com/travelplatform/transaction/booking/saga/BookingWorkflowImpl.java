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
 * If the airline takes the booking but has not issued the ticket yet (pending), the saga checks
 * back with growing pauses and undoes nothing meanwhile: the ticket may still be issued. If it
 * has not settled within a day, the booking is handed to operations with points and payment
 * still held.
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

    /** Status checks while the airline is ticketing: one attempt each, the loop does the retrying. */
    private final BookingActivities ticketChecks = Workflow.newActivityStub(BookingActivities.class, ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(45))
            .setRetryOptions(RetryOptions.newBuilder().setMaximumAttempts(1).build())
            .build());

    /** How long to keep checking on a ticket the airline has not issued before asking people to look. */
    static final Duration TICKET_WAIT_LIMIT = Duration.ofHours(24);
    static final Duration MAX_TICKET_CHECK = Duration.ofMinutes(10);
    static final Duration DEFAULT_FIRST_TICKET_CHECK = Duration.ofSeconds(20);

    /**
     * Pause before the first check on a pending ticket. Set once at startup from configuration
     * (tests shorten it); constant for the life of the worker, so replays see the same value.
     */
    private static volatile Duration firstTicketCheck = DEFAULT_FIRST_TICKET_CHECK;

    public static void useFirstTicketCheck(Duration pause) {
        firstTicketCheck = pause;
    }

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
            if (ticket.pending()) {
                ticket = awaitTicket(tenant, bookingId);
                if (ticket == null) {
                    // Still not settled after a day: hold everything as it is and hand over to people.
                    mustSucceed.markNeedsAttention(tenant, bookingId);
                    return "NEEDS_ATTENTION";
                }
            }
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

    /**
     * The airline has the booking but has not ticketed it. Nothing may be undone now, because
     * the ticket may still be issued: check back with growing pauses until it settles. A failed
     * check (the supplier is unreachable) is not an answer, so it just waits for the next one.
     *
     * @return the settled outcome, or null if it has not settled within {@link #TICKET_WAIT_LIMIT}
     */
    private StepResult awaitTicket(String tenant, String bookingId) {
        Duration pause = firstTicketCheck;
        Duration waited = Duration.ZERO;
        while (waited.compareTo(TICKET_WAIT_LIMIT) < 0) {
            Workflow.sleep(pause);
            waited = waited.plus(pause);
            pause = pause.multipliedBy(2).compareTo(MAX_TICKET_CHECK) > 0 ? MAX_TICKET_CHECK : pause.multipliedBy(2);
            try {
                StepResult result = ticketChecks.ticket(tenant, bookingId);
                if (!result.pending()) {
                    return result;
                }
            } catch (ActivityFailure e) {
                // The supplier could not be asked this time; ask again after the next pause.
            }
        }
        return null;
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
