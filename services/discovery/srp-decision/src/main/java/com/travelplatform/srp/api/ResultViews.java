package com.travelplatform.srp.api;

import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Money;
import com.travelplatform.srp.engine.JourneyOption;
import com.travelplatform.srp.engine.PricedFare;
import com.travelplatform.srp.engine.SrpResult;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Set;

/**
 * Customer-facing shapes. No supplier names, net prices or margins: those appear only in the
 * console's decision trace.
 */
final class ResultViews {

    record MoneyView(String amount, String currency) {
        static MoneyView of(Money m) {
            return m == null ? null : new MoneyView(m.amount().toPlainString(), m.currency().getCurrencyCode());
        }
    }

    record SegmentView(String carrierCode, String flightNumber, String origin, String destination,
                       OffsetDateTime departure, OffsetDateTime arrival) {
        static SegmentView of(FlightSegment s) {
            return new SegmentView(s.carrierCode(), s.flightNumber(), s.origin().value(), s.destination().value(),
                    s.departure(), s.arrival());
        }
    }

    record FareView(String offerRef, String fareFamily, String fareType, MoneyView price, MoneyView strikePrice,
                    String promotion, boolean refundable, int checkedBaggageKg, int seatsLeft) {
        static FareView of(PricedFare f) {
            return new FareView(ResultViews.offerRef(f), f.offer().fareFamily(), f.offer().fareType().name(), MoneyView.of(f.sell()),
                    f.discounted() ? MoneyView.of(f.gross()) : null, f.discounted() ? f.promotion().label() : null,
                    f.offer().refundable(), f.offer().checkedBaggageKg(), f.offer().seatsLeft());
        }
    }

    record JourneyView(String journeyKey, List<SegmentView> segments, int stops, long durationMinutes,
                       Set<JourneyOption.Badge> badges, MoneyView fromPrice, List<FareView> fares) {
        static JourneyView of(JourneyOption j) {
            return new JourneyView(j.journeyKey(), j.itinerary().segments().stream().map(SegmentView::of).toList(),
                    j.itinerary().stops(), j.itinerary().totalDuration().toMinutes(), j.badges(),
                    MoneyView.of(j.from().sell()), j.fares().stream().map(FareView::of).toList());
        }
    }

    record SummaryView(MoneyView cheapestPrice, long fastestMinutes, MoneyView fastestPrice, MoneyView recommendedPrice) {
        static SummaryView of(SrpResult.Summary s) {
            return s == null ? null : new SummaryView(MoneyView.of(s.cheapestPrice()), s.fastestMinutes(),
                    MoneyView.of(s.fastestPrice()), MoneyView.of(s.recommendedPrice()));
        }
    }

    record ResultsView(int count, SummaryView summary, SrpResult.TopPick topPick, List<JourneyView> journeys) {
        static ResultsView of(SrpResult r) {
            return new ResultsView(r.journeys().size(), SummaryView.of(r.summary()), r.topPick(),
                    r.journeys().stream().map(JourneyView::of).toList());
        }
    }

    /** Console-only view of how one fare was decided. */
    record DecisionView(String journeyKey, String fareFamily, String supplierId, MoneyView net, String markupRule,
                        MoneyView markup, MoneyView discount, String promotion, MoneyView sell, MoneyView margin) {
        static DecisionView of(PricedFare f) {
            return new DecisionView(f.offer().itinerary().journeyKey(), f.offer().fareFamily(), f.offer().supplierId().value(),
                    MoneyView.of(f.net()), f.markupRule(), MoneyView.of(f.markup()), MoneyView.of(f.discount()),
                    f.promotion() == null ? null : f.promotion().id(), MoneyView.of(f.sell()), MoneyView.of(f.margin()));
        }
    }

    record SimulationSide(SummaryView summary, SrpResult.TopPick topPick, SrpResult.Stats stats, List<DecisionView> topFive) {
        static SimulationSide of(SrpResult r) {
            return new SimulationSide(SummaryView.of(r.summary()), r.topPick(), r.stats(),
                    r.journeys().stream().limit(5).map(j -> DecisionView.of(j.from())).toList());
        }
    }

    record SimulationView(SimulationSide current, SimulationSide draft, boolean topPickChanged, MoneyView marginChange) {}

    /** Opaque reference the booking flow passes back; encodes supplier and supplier offer id. */
    static String offerRef(PricedFare f) {
        String raw = f.offer().supplierId().value() + "|" + f.offer().offerId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Supplier and offer id from an {@link #offerRef(PricedFare)}; IllegalArgumentException if malformed. */
    static String[] decodeOfferRef(String ref) {
        String raw;
        try {
            raw = new String(Base64.getUrlDecoder().decode(ref), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("offerRef is not valid");
        }
        int bar = raw.indexOf('|');
        if (bar <= 0 || bar == raw.length() - 1) {
            throw new IllegalArgumentException("offerRef is not valid");
        }
        return new String[] {raw.substring(0, bar), raw.substring(bar + 1)};
    }

    /**
     * A priced offer for checkout. Includes net, markup and margin: for the booking service and
     * the BFF only, which shows the customer the sell price and the offer, never the margin.
     */
    record QuoteView(String offerRef, String supplierId, String offerId, String journeyKey, List<SegmentView> segments,
                     String fareFamily, String fareType, boolean refundable, int checkedBaggageKg, int seatsLeft,
                     java.time.Instant expiresAt, MoneyView net, MoneyView markup, MoneyView gross, MoneyView discount,
                     String promotion, MoneyView sell, MoneyView margin) {
        static QuoteView of(PricedFare f) {
            return new QuoteView(ResultViews.offerRef(f), f.offer().supplierId().value(), f.offer().offerId(),
                    f.offer().itinerary().journeyKey(), f.offer().itinerary().segments().stream().map(SegmentView::of).toList(),
                    f.offer().fareFamily(), f.offer().fareType().name(), f.offer().refundable(), f.offer().checkedBaggageKg(),
                    f.offer().seatsLeft(), f.offer().expiresAt(), MoneyView.of(f.net()), MoneyView.of(f.markup()),
                    MoneyView.of(f.gross()), MoneyView.of(f.discount()), f.discounted() ? f.promotion().label() : null,
                    MoneyView.of(f.sell()), MoneyView.of(f.margin()));
        }
    }

    private ResultViews() {}
}
