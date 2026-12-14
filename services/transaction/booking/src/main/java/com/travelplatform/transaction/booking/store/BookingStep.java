package com.travelplatform.transaction.booking.store;

/** Where a booking's saga is, for the processing screen. */
public enum BookingStep {
    RECEIVED, PRICE_CHECKED, POINTS_HELD, PAYMENT_AUTHORIZED,
    /** The airline has the booking but has not issued the ticket yet; the saga checks back. */
    TICKET_PENDING,
    TICKETED, DONE, UNDONE
}
