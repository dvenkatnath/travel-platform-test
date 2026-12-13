package com.travelplatform.srp.engine;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.Money;
import com.travelplatform.srp.engine.JourneyOption.Badge;
import com.travelplatform.srp.policy.CustomerContext;
import com.travelplatform.srp.policy.SrpPolicy;
import com.travelplatform.srp.policy.Strategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns net supplier offers into a bank's results page, in five steps:
 * <ol>
 *   <li><b>Eligibility</b>: special fares only for customers the bank says qualify.</li>
 *   <li><b>Pricing</b>: markup, best promotion, guardrails ({@link Pricer}).</li>
 *   <li><b>Cheapest source</b>: when several suppliers sell the same fare on the same flights, keep the cheapest.</li>
 *   <li><b>Ranking</b>: score journeys by the bank's strategy; the top pick must stay close to the cheapest.</li>
 *   <li><b>Explanation</b>: badges and plain-language reasons for the top pick.</li>
 * </ol>
 * Pure and deterministic: same offers, policy and customer give the same page, which is what
 * makes simulation of a draft policy trustworthy.
 */
public final class SrpEngine {

    private static final Comparator<PricedFare> BY_SELL_THEN_MARGIN = Comparator
            .comparing(PricedFare::sell)
            .thenComparing(PricedFare::margin, Comparator.reverseOrder());

    /**
     * Prices one offer the customer chose, with the same rules as the results page, so the price
     * at checkout matches what was shown unless the supplier's net price moved.
     *
     * @throws NotEligibleException when the customer may not buy this fare type
     */
    public PricedFare quote(FareOffer offer, SrpPolicy policy, CustomerContext customer, LocalDate today) {
        if (!customer.mayBuy(offer.fareType())) {
            throw new NotEligibleException(offer.fareType());
        }
        return new Pricer(policy, customer, today).price(offer);
    }

    public SrpResult decide(List<FareOffer> offers, SrpPolicy policy, CustomerContext customer, SortOrder sort, LocalDate today) {
        List<FareOffer> eligible = offers.stream().filter(o -> customer.mayBuy(o.fareType())).toList();
        int ineligible = offers.size() - eligible.size();
        if (eligible.isEmpty()) {
            return SrpResult.empty(offers.size(), ineligible);
        }

        Pricer pricer = new Pricer(policy, customer, today);
        Map<String, PricedFare> cheapestPerFare = new LinkedHashMap<>();
        for (FareOffer offer : eligible) {
            PricedFare priced = pricer.price(offer);
            String key = offer.itinerary().journeyKey() + "|" + offer.fareFamily() + "|" + offer.fareType();
            cheapestPerFare.merge(key, priced, (a, b) -> BY_SELL_THEN_MARGIN.compare(a, b) <= 0 ? a : b);
        }
        int duplicates = eligible.size() - cheapestPerFare.size();

        Map<String, List<PricedFare>> byJourney = cheapestPerFare.values().stream()
                .collect(Collectors.groupingBy(f -> f.offer().itinerary().journeyKey(), LinkedHashMap::new, Collectors.toList()));
        List<JourneyOption> journeys = new ArrayList<>();
        byJourney.forEach((key, fares) -> {
            List<PricedFare> sorted = fares.stream().sorted(BY_SELL_THEN_MARGIN).toList();
            journeys.add(new JourneyOption(key, sorted.getFirst().offer().itinerary(), sorted, 0, Set.of()));
        });

        List<JourneyOption> scored = score(journeys, policy.strategy());
        JourneyOption cheapest = scored.stream().min(Comparator.comparing((JourneyOption j) -> j.from().sell())
                .thenComparing(j -> j.itinerary().totalDuration())).orElseThrow();
        JourneyOption fastest = scored.stream().min(Comparator.comparing((JourneyOption j) -> j.itinerary().totalDuration())
                .thenComparing(j -> j.from().sell())).orElseThrow();

        BigDecimal ceiling = cheapest.from().sell().amount()
                .multiply(BigDecimal.ONE.add(policy.guardrails().maxTopPickPremiumPercent().movePointLeft(2)));
        List<JourneyOption> recommended = new ArrayList<>(scored.stream()
                .sorted(Comparator.comparingDouble(JourneyOption::score).reversed().thenComparing(j -> j.from().sell()))
                .toList());
        JourneyOption top = recommended.stream()
                .filter(j -> j.from().sell().amount().compareTo(ceiling) <= 0)
                .findFirst()
                .orElse(cheapest);
        recommended.remove(top);
        recommended.addFirst(top);

        List<JourneyOption> badged = new ArrayList<>();
        for (JourneyOption j : recommended) {
            Set<Badge> badges = EnumSet.noneOf(Badge.class);
            if (j == top) badges.add(Badge.RECOMMENDED);
            if (j == cheapest) badges.add(Badge.CHEAPEST);
            if (j == fastest) badges.add(Badge.FASTEST);
            if (j.fares().stream().anyMatch(PricedFare::discounted)) badges.add(Badge.PROMO);
            badged.add(j.withBadges(badges));
        }

        List<JourneyOption> ordered = switch (sort) {
            case RECOMMENDED -> badged;
            case CHEAPEST -> badged.stream().sorted(Comparator.comparing((JourneyOption j) -> j.from().sell())
                    .thenComparing(j -> j.itinerary().totalDuration())).toList();
            case FASTEST -> badged.stream().sorted(Comparator.comparing((JourneyOption j) -> j.itinerary().totalDuration())
                    .thenComparing(j -> j.from().sell())).toList();
            case EARLIEST -> badged.stream().sorted(Comparator.comparing(
                    (JourneyOption j) -> j.itinerary().segments().getFirst().departure())).toList();
        };

        int promos = (int) badged.stream().flatMap(j -> j.fares().stream()).filter(PricedFare::discounted).count();
        Money totalMargin = badged.stream().map(j -> j.from().margin()).reduce(Money.inr(0), Money::plus);
        return new SrpResult(ordered,
                new SrpResult.Summary(cheapest.from().sell(), fastest.itinerary().totalDuration().toMinutes(),
                        fastest.from().sell(), top.from().sell()),
                new SrpResult.TopPick(top.journeyKey(), Explainer.reasons(top, cheapest, fastest)),
                new SrpResult.Stats(offers.size(), ineligible, duplicates, promos, totalMargin));
    }

    private static List<JourneyOption> score(List<JourneyOption> journeys, Strategy w) {
        BigDecimal minPrice = journeys.stream().map(j -> j.from().sell().amount()).min(BigDecimal::compareTo).orElseThrow();
        long minMinutes = journeys.stream().mapToLong(j -> j.itinerary().totalDuration().toMinutes()).min().orElseThrow();
        BigDecimal maxMargin = journeys.stream().map(j -> j.from().margin().amount()).max(BigDecimal::compareTo).orElseThrow();
        return journeys.stream().map(j -> {
            double price = minPrice.divide(j.from().sell().amount(), 6, RoundingMode.HALF_UP).doubleValue();
            double duration = (double) minMinutes / j.itinerary().totalDuration().toMinutes();
            double stops = 1.0 / (1 + j.itinerary().stops());
            int hour = j.itinerary().segments().getFirst().departure().getHour();
            double convenience = hour >= 6 && hour < 22 ? 1.0 : 0.5;
            double margin = maxMargin.signum() > 0
                    ? j.from().margin().amount().divide(maxMargin, 6, RoundingMode.HALF_UP).doubleValue() : 0;
            return j.withScore(w.price * price + w.duration * duration + w.stops * stops
                    + w.convenience * convenience + w.margin * margin);
        }).toList();
    }
}
