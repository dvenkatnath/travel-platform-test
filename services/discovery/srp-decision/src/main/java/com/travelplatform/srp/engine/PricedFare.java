package com.travelplatform.srp.engine;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.Money;
import com.travelplatform.srp.policy.Promotion;

/**
 * One offer after pricing. {@code gross} is net plus markup, {@code sell} is what the customer
 * pays after any promotion, and {@code margin} is what we keep after platform-funded discounts.
 */
public record PricedFare(FareOffer offer, Money net, Money markup, String markupRule, Money gross,
                         Money discount, Promotion promotion, Money sell, Money margin) {

    public boolean discounted() {
        return promotion != null && discount.amount().signum() > 0;
    }
}
