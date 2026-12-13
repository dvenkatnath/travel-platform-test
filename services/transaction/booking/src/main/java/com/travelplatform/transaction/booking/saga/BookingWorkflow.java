package com.travelplatform.transaction.booking.saga;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface BookingWorkflow {

    String TASK_QUEUE = "booking";

    /** Runs one booking to CONFIRMED or FAILED and returns that status. */
    @WorkflowMethod
    String book(String tenant, String bookingId);

    static String workflowId(String tenant, String bookingId) {
        return "booking-" + tenant + "-" + bookingId;
    }
}
