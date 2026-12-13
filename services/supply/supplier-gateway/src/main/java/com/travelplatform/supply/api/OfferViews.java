package com.travelplatform.supply.api;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Money;
import com.travelplatform.supply.search.SearchResult;
import com.travelplatform.supply.search.SupplierOutcome;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

/** JSON shapes matching libs/ts/travel-model: plain strings for codes, decimal strings for money. */
final class OfferViews {

    record MoneyView(String amount, String currency) {
        static MoneyView of(Money m) {
            return new MoneyView(m.amount().toPlainString(), m.currency().getCurrencyCode());
        }
    }

    record SegmentView(String carrierCode, String flightNumber, String origin, String destination,
                       OffsetDateTime departure, OffsetDateTime arrival) {
        static SegmentView of(FlightSegment s) {
            return new SegmentView(s.carrierCode(), s.flightNumber(), s.origin().value(), s.destination().value(),
                    s.departure(), s.arrival());
        }
    }

    record PriceView(MoneyView baseFare, MoneyView taxes, MoneyView supplierFees, MoneyView netTotal) {}

    record OfferView(String supplierId, String offerId, String journeyKey, List<SegmentView> segments, int stops,
                     long durationMinutes, String cabin, String fareType, String fareFamily, PriceView price,
                     boolean refundable, int checkedBaggageKg, int seatsLeft, Instant expiresAt) {
        static OfferView of(FareOffer o) {
            return new OfferView(o.supplierId().value(), o.offerId(), o.itinerary().journeyKey(),
                    o.itinerary().segments().stream().map(SegmentView::of).toList(), o.itinerary().stops(),
                    o.itinerary().totalDuration().toMinutes(), o.cabin().name(), o.fareType().name(), o.fareFamily(),
                    new PriceView(MoneyView.of(o.price().baseFare()), MoneyView.of(o.price().taxes()),
                            MoneyView.of(o.price().supplierFees()), MoneyView.of(o.price().netTotal())),
                    o.refundable(), o.checkedBaggageKg(), o.seatsLeft(), o.expiresAt());
        }
    }

    record OutcomeView(String supplierId, String status, int offers, long latencyMs, String detail) {
        static OutcomeView of(SupplierOutcome s) {
            return new OutcomeView(s.supplier().value(), s.status().name(), s.offers(), s.latencyMs(), s.detail());
        }
    }

    record SearchView(int count, List<OfferView> offers, List<OutcomeView> suppliers) {
        static SearchView of(SearchResult r) {
            return new SearchView(r.offers().size(), r.offers().stream().map(OfferView::of).toList(),
                    r.suppliers().stream().map(OutcomeView::of).toList());
        }
    }

    private OfferViews() {}
}
