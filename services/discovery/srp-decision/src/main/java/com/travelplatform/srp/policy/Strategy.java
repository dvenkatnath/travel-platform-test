package com.travelplatform.srp.policy;

/**
 * How the Recommended sort balances the customer's interest against ours. Weights add up to 1.
 * Guardrails apply whatever the strategy, so margin never buries a clearly better deal.
 */
public enum Strategy {
    CUSTOMER_FIRST(0.50, 0.30, 0.15, 0.05, 0.00),
    BALANCED(0.45, 0.25, 0.10, 0.05, 0.15),
    MARGIN_FIRST(0.35, 0.20, 0.10, 0.05, 0.30);

    public final double price;
    public final double duration;
    public final double stops;
    public final double convenience;
    public final double margin;

    Strategy(double price, double duration, double stops, double convenience, double margin) {
        this.price = price;
        this.duration = duration;
        this.stops = stops;
        this.convenience = convenience;
        this.margin = margin;
    }
}
