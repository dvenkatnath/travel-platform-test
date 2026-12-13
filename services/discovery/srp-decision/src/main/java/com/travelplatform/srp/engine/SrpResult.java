package com.travelplatform.srp.engine;

import com.travelplatform.model.Money;
import java.util.List;

/**
 * The decided results page.
 *
 * @param summary values for the sort tabs (the cheapest price, the fastest duration, the
 *                recommended price), shown even when another sort is selected
 * @param topPick the Recommended journey and plain-language reasons for it
 * @param stats   what the engine did, for the console and simulation
 */
public record SrpResult(List<JourneyOption> journeys, Summary summary, TopPick topPick, Stats stats) {

    public record Summary(Money cheapestPrice, long fastestMinutes, Money fastestPrice, Money recommendedPrice) {}

    public record TopPick(String journeyKey, List<String> reasons) {}

    public record Stats(int offersIn, int ineligibleRemoved, int duplicatesRemoved, int promotionsApplied,
                        Money totalMarginOfShownFromFares) {}

    public static SrpResult empty(int offersIn, int ineligible) {
        return new SrpResult(List.of(), null, null, new Stats(offersIn, ineligible, 0, 0, Money.inr(0)));
    }
}
