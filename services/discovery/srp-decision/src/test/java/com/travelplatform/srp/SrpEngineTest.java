package com.travelplatform.srp;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.Money;
import com.travelplatform.srp.engine.JourneyOption;
import com.travelplatform.srp.engine.JourneyOption.Badge;
import com.travelplatform.srp.engine.PricedFare;
import com.travelplatform.srp.engine.SortOrder;
import com.travelplatform.srp.engine.SrpEngine;
import com.travelplatform.srp.engine.SrpResult;
import com.travelplatform.srp.policy.CustomerContext;
import com.travelplatform.srp.policy.Guardrails;
import com.travelplatform.srp.policy.MarkupRule;
import com.travelplatform.srp.policy.Match;
import com.travelplatform.srp.policy.Promotion;
import com.travelplatform.srp.policy.SrpPolicy;
import com.travelplatform.srp.policy.Strategy;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SrpEngineTest {

    private final List<FareOffer> offers = MockMarket.delBom();
    private final SrpEngine engine = new SrpEngine();

    private static SrpPolicy policy(Strategy strategy, Promotion... promotions) {
        return new SrpPolicy(strategy, new MarkupRule("default", null, new BigDecimal("3"), new BigDecimal("99")),
                List.of(), List.of(promotions), new Guardrails(new BigDecimal("100"), new BigDecimal("8"), new BigDecimal("10")));
    }

    private SrpResult decide(SrpPolicy policy, CustomerContext customer, SortOrder sort) {
        return engine.decide(offers, policy, customer, sort, MockMarket.TODAY);
    }

    private static List<PricedFare> allFares(SrpResult r) {
        return r.journeys().stream().flatMap(j -> j.fares().stream()).toList();
    }

    @Test
    void specialFaresAreShownOnlyToEligibleCustomers() {
        SrpResult standard = decide(policy(Strategy.BALANCED), CustomerContext.standard(), SortOrder.CHEAPEST);
        assertThat(allFares(standard)).allMatch(f -> f.offer().fareType() == FareType.PUBLISHED);
        assertThat(standard.stats().ineligibleRemoved()).isPositive();

        SrpResult student = decide(policy(Strategy.BALANCED), new CustomerContext("STANDARD", Set.of(FareType.STUDENT)), SortOrder.CHEAPEST);
        assertThat(allFares(student)).anyMatch(f -> f.offer().fareType() == FareType.STUDENT);
        assertThat(allFares(student)).noneMatch(f -> f.offer().fareType() == FareType.SENIOR_CITIZEN);
        assertThat(student.summary().cheapestPrice()).isLessThan(standard.summary().cheapestPrice());
    }

    @Test
    void eachFareComesFromTheCheapestSupplierSellingIt() {
        SrpResult result = decide(policy(Strategy.BALANCED), CustomerContext.standard(), SortOrder.CHEAPEST);
        assertThat(result.stats().duplicatesRemoved()).isPositive();
        for (JourneyOption journey : result.journeys()) {
            for (PricedFare shown : journey.fares()) {
                Money cheapestNet = offers.stream()
                        .filter(o -> o.itinerary().journeyKey().equals(journey.journeyKey())
                                && o.fareFamily().equals(shown.offer().fareFamily())
                                && o.fareType() == shown.offer().fareType())
                        .map(o -> o.price().netTotal())
                        .min(Comparator.naturalOrder()).orElseThrow();
                assertThat(shown.net()).isEqualTo(cheapestNet);
            }
        }
    }

    @Test
    void markupIsAppliedAndCappedAndPricesAreWholeRupees() {
        SrpResult result = decide(policy(Strategy.BALANCED), CustomerContext.standard(), SortOrder.CHEAPEST);
        for (PricedFare f : allFares(result)) {
            assertThat(f.sell().amount().stripTrailingZeros().scale()).isLessThanOrEqualTo(0);
            assertThat(f.markup().amount()).isPositive();
            assertThat(f.markup().amount()).isLessThanOrEqualTo(f.net().amount().multiply(new BigDecimal("0.08")).add(BigDecimal.ONE));
        }
    }

    @Test
    void routeSpecificMarkupRulesWinOverTheDefault() {
        SrpPolicy p = new SrpPolicy(Strategy.BALANCED, new MarkupRule("default", null, new BigDecimal("3"), null),
                List.of(new MarkupRule("DEL-BOM zero markup", new Match("DEL", "BOM", null, null, null), BigDecimal.ZERO, BigDecimal.ZERO)),
                List.of(), null);
        assertThat(allFares(decide(p, CustomerContext.standard(), SortOrder.CHEAPEST)))
                .allMatch(f -> f.markupRule().equals("DEL-BOM zero markup") && f.markup().amount().compareTo(BigDecimal.ONE) < 0);
    }

    @Test
    void platformFundedPromotionsNeverBreakTheMarginFloor() {
        Promotion big = new Promotion("p1", "₹2000 off", null, null, new BigDecimal("2000"), null, null, null, Promotion.FundedBy.PLATFORM);
        SrpResult result = decide(policy(Strategy.BALANCED, big), CustomerContext.standard(), SortOrder.CHEAPEST);
        assertThat(allFares(result)).allSatisfy(f -> assertThat(f.margin().amount()).isGreaterThanOrEqualTo(new BigDecimal("100")));
    }

    @Test
    void bankFundedPromotionsKeepOurMargin() {
        Promotion card = new Promotion("card", "₹300 off with Aurora card", null, null, new BigDecimal("300"), null, null, null,
                Promotion.FundedBy.BANK);
        SrpResult result = decide(policy(Strategy.BALANCED, card), CustomerContext.standard(), SortOrder.CHEAPEST);
        assertThat(allFares(result)).allSatisfy(f -> {
            assertThat(f.discount()).isEqualTo(Money.inr(300));
            assertThat(f.margin()).isEqualTo(f.markup());
        });
        assertThat(result.journeys()).allMatch(j -> j.badges().contains(Badge.PROMO));
    }

    @Test
    void expiredAndNonMatchingPromotionsAreIgnored() {
        Promotion expired = new Promotion("old", "Old sale", null, BigDecimal.TEN, null, null,
                MockMarket.TODAY.minusDays(30), MockMarket.TODAY.minusDays(1), Promotion.FundedBy.BANK);
        Promotion elsewhere = new Promotion("goa", "Goa sale", new Match(null, "GOI", null, null, null), BigDecimal.TEN, null,
                null, null, null, Promotion.FundedBy.BANK);
        assertThat(decide(policy(Strategy.BALANCED, expired, elsewhere), CustomerContext.standard(), SortOrder.CHEAPEST)
                .stats().promotionsApplied()).isZero();
    }

    @Test
    void theTopPickNeverCostsMuchMoreThanTheCheapest() {
        for (Strategy s : Strategy.values()) {
            SrpResult r = decide(policy(s), CustomerContext.standard(), SortOrder.RECOMMENDED);
            JourneyOption top = r.journeys().getFirst();
            assertThat(top.badges()).contains(Badge.RECOMMENDED);
            assertThat(top.from().sell().amount())
                    .isLessThanOrEqualTo(r.summary().cheapestPrice().amount().multiply(new BigDecimal("1.10")));
            assertThat(r.topPick().reasons()).isNotEmpty().hasSizeLessThanOrEqualTo(3);
        }
    }

    @Test
    void sortsAndSummaryAgree() {
        SrpResult cheapest = decide(policy(Strategy.BALANCED), CustomerContext.standard(), SortOrder.CHEAPEST);
        SrpResult fastest = decide(policy(Strategy.BALANCED), CustomerContext.standard(), SortOrder.FASTEST);
        assertThat(cheapest.journeys().getFirst().from().sell()).isEqualTo(cheapest.summary().cheapestPrice());
        assertThat(cheapest.journeys().getFirst().badges()).contains(Badge.CHEAPEST);
        assertThat(fastest.journeys().getFirst().itinerary().totalDuration().toMinutes()).isEqualTo(fastest.summary().fastestMinutes());
        assertThat(fastest.journeys().getFirst().badges()).contains(Badge.FASTEST);
        assertThat(cheapest.journeys()).extracting(JourneyOption::journeyKey)
                .containsExactlyInAnyOrderElementsOf(fastest.journeys().stream().map(JourneyOption::journeyKey).toList());
    }

    @Test
    void sameInputsGiveTheSamePage() {
        SrpResult a = decide(policy(Strategy.MARGIN_FIRST), CustomerContext.standard(), SortOrder.RECOMMENDED);
        SrpResult b = decide(policy(Strategy.MARGIN_FIRST), CustomerContext.standard(), SortOrder.RECOMMENDED);
        assertThat(a.journeys()).extracting(JourneyOption::journeyKey)
                .containsExactlyElementsOf(b.journeys().stream().map(JourneyOption::journeyKey).toList());
    }

    @Test
    void marginFirstEarnsAtLeastAsMuchOnTheTopPickAsCustomerFirst() {
        SrpResult customerFirst = decide(policy(Strategy.CUSTOMER_FIRST), CustomerContext.standard(), SortOrder.RECOMMENDED);
        SrpResult marginFirst = decide(policy(Strategy.MARGIN_FIRST), CustomerContext.standard(), SortOrder.RECOMMENDED);
        assertThat(marginFirst.journeys().getFirst().from().margin())
                .isGreaterThanOrEqualTo(customerFirst.journeys().getFirst().from().margin());
    }
}
