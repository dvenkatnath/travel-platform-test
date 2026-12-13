package com.travelplatform.transaction.booking.store;

/** Why a booking failed, in terms the app can explain to the customer. */
public enum FailureCode {
    FARE_GONE("This fare is no longer available. Please pick another flight."),
    PRICE_CHANGED("The airline changed the price. Please review the new price."),
    NOT_ENOUGH_POINTS("You don't have enough points for this. Try fewer points."),
    PAYMENT_DECLINED("Your payment was declined. Nothing was charged."),
    AIRLINE_REJECTED("The airline could not confirm this booking. Nothing was charged."),
    TOO_MANY_POINTS("You chose more points than this fare needs. Try fewer points."),
    TECHNICAL("Something went wrong on our side. Nothing was charged.");

    private final String customerMessage;

    FailureCode(String customerMessage) {
        this.customerMessage = customerMessage;
    }

    public String customerMessage() {
        return customerMessage;
    }
}
