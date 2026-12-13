package com.travelplatform.srp.engine;

import com.travelplatform.model.Itinerary;
import java.util.List;
import java.util.Set;

/**
 * One journey on the results page with its fare choices (the fare sheet), cheapest first.
 * Which supplier sells each fare is decided here and never shown to the customer.
 */
public record JourneyOption(String journeyKey, Itinerary itinerary, List<PricedFare> fares, double score,
                            Set<Badge> badges) {

    public enum Badge { RECOMMENDED, CHEAPEST, FASTEST, PROMO }

    public PricedFare from() {
        return fares.getFirst();
    }

    JourneyOption withScore(double newScore) {
        return new JourneyOption(journeyKey, itinerary, fares, newScore, badges);
    }

    JourneyOption withBadges(Set<Badge> newBadges) {
        return new JourneyOption(journeyKey, itinerary, fares, score, Set.copyOf(newBadges));
    }
}
