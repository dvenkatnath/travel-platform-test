package com.travelplatform.srp.engine;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Money;
import com.travelplatform.srp.policy.CustomerContext;
import com.travelplatform.srp.policy.Guardrails;
import com.travelplatform.srp.policy.MarkupRule;
import com.travelplatform.srp.policy.Match;
import com.travelplatform.srp.policy.Promotion;
import com.travelplatform.srp.policy.SrpPolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** Applies markup, then the best live promotion, within the guardrails. Prices are whole rupees. */
final class Pricer {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final SrpPolicy policy;
    private final CustomerContext customer;
    private final LocalDate today;

    Pricer(SrpPolicy policy, CustomerContext customer, LocalDate today) {
        this.policy = policy;
        this.customer = customer;
        this.today = today;
    }

    PricedFare price(FareOffer offer) {
        Money net = offer.price().netTotal();
        MarkupRule rule = policy.markupRules().stream()
                .filter(r -> matches(r.match(), offer))
                .findFirst()
                .orElse(policy.defaultMarkup());
        Guardrails guard = policy.guardrails();

        BigDecimal markup = net.amount().multiply(rule.percent()).divide(HUNDRED, 2, RoundingMode.HALF_UP).add(rule.fixedInr());
        BigDecimal cap = net.amount().multiply(guard.maxMarkupPercent()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        markup = markup.min(cap);
        // Customers see whole rupees; round the gross price up and keep the rounding in the markup.
        BigDecimal gross = net.amount().add(markup).setScale(0, RoundingMode.CEILING);
        markup = gross.subtract(net.amount());

        Promotion best = null;
        BigDecimal bestDiscount = BigDecimal.ZERO;
        for (Promotion promo : policy.promotions()) {
            if (!promo.liveOn(today) || !matches(promo.match(), offer)) {
                continue;
            }
            BigDecimal discount = gross.multiply(promo.percentOff()).divide(HUNDRED, 0, RoundingMode.DOWN).add(promo.fixedOffInr());
            if (promo.maxOffInr() != null) {
                discount = discount.min(promo.maxOffInr());
            }
            if (promo.fundedBy() == Promotion.FundedBy.PLATFORM) {
                discount = discount.min(markup.subtract(guard.minMarginInr()).max(BigDecimal.ZERO));
            }
            discount = discount.setScale(0, RoundingMode.DOWN);
            if (discount.compareTo(bestDiscount) > 0) {
                best = promo;
                bestDiscount = discount;
            }
        }
        BigDecimal margin = best != null && best.fundedBy() == Promotion.FundedBy.PLATFORM ? markup.subtract(bestDiscount) : markup;
        return new PricedFare(offer, net, inr(markup), rule.name(), inr(gross), inr(bestDiscount), best,
                inr(gross.subtract(bestDiscount)), inr(margin));
    }

    private boolean matches(Match match, FareOffer offer) {
        FlightSegment first = offer.itinerary().segments().getFirst();
        return match.matches(offer.itinerary().origin().value(), offer.itinerary().destination().value(),
                first.carrierCode(), offer.fareType(), customer.segment());
    }

    private static Money inr(BigDecimal amount) {
        return new Money(amount, Money.INR);
    }
}
