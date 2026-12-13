package com.travelplatform.transaction.booking.store;

public enum BookingStatus {
    /** The saga is running. */
    PENDING,
    CONFIRMED,
    /** Nothing was charged: every step that ran was undone. See the failure code. */
    FAILED
}
