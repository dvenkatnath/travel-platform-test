package com.travelplatform.transaction.booking.api;

import com.travelplatform.transaction.booking.store.Booking;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** What the BFF may show a customer: no net price, margin, supplier or payment token. */
final class BookingViews {

    record Money(String amount, String currency) {
        static Money of(BigDecimal amount, String currency) {
            return amount == null ? null : new Money(amount.toPlainString(), currency);
        }
    }

    record Failure(String code, String message) {}

    record TravellerName(String type, String name) {}

    record BookingView(String id, String status, String step, String pnr, JsonNode segments, JsonNode search,
                       String fareFamily, String fareType, String promotion, Money price, long pointsUsed, Money pointsValue,
                       Money cardAmount, String paymentLabel, List<TravellerName> travellers, Failure failure, Instant createdAt) {

        static BookingView of(Booking b, JsonMapper json) {
            List<TravellerName> names = new ArrayList<>();
            for (JsonNode t : json.readTree(b.travellersJson())) {
                String title = t.path("title").asString("");
                names.add(new TravellerName(t.path("type").asString(),
                        (title.isBlank() ? "" : title + " ") + t.path("firstName").asString() + " " + t.path("lastName").asString()));
            }
            return new BookingView(b.id(), b.status().name(), b.step().name(), b.pnr(),
                    b.itineraryJson() == null ? null : json.readTree(b.itineraryJson()), json.readTree(b.searchJson()),
                    b.fareFamily(), b.fareType(), b.promotion(), Money.of(b.sell() == null ? b.expectedSell() : b.sell(), b.currency()),
                    b.pointsUsed(), Money.of(b.pointsValue(), b.currency()), Money.of(b.cardAmount(), b.currency()), b.paymentLabel(),
                    names, b.failureCode() == null ? null : new Failure(b.failureCode().name(), b.failureCode().customerMessage()),
                    b.createdAt());
        }
    }

    private BookingViews() {}
}
