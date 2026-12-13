package com.travelplatform.transaction.booking.clients;

import java.math.BigDecimal;

/**
 * What the booking saga needs from other services. Each answer is a business outcome; a
 * technical failure is an exception, which the saga retries and then treats as TECHNICAL.
 */
public final class Clients {

    public interface Pricing {
        QuoteOutcome quote(String tenant, String offerRef, String searchJson, String segment, Iterable<String> eligibleFareTypes);
    }

    public interface Supplier {
        TicketOutcome book(String tenant, String supplierId, String offerId, String searchJson, String travellersJson,
                           String contactJson, String idempotencyKey);

        void cancel(String tenant, String supplierId, String supplierRef);
    }

    public interface Loyalty {
        HoldOutcome hold(String tenant, String memberId, long points, String idempotencyKey);

        void commit(String tenant, String holdId);

        void release(String tenant, String holdId);
    }

    public interface Payments {
        PaymentOutcome authorize(String tenant, BigDecimal amount, String methodType, String token, String idempotencyKey,
                                 String reference);

        void capture(String tenant, String paymentId);

        void voidPayment(String tenant, String paymentId);
    }

    public record Quote(String supplierId, String offerId, String segmentsJson, String fareFamily, String fareType,
                        String promotion, BigDecimal sell, BigDecimal net, BigDecimal margin) {}

    public record QuoteOutcome(Kind kind, Quote quote) {
        public enum Kind { OK, GONE, NOT_ELIGIBLE }

        public static QuoteOutcome ok(Quote quote) {
            return new QuoteOutcome(Kind.OK, quote);
        }

        public static QuoteOutcome of(Kind kind) {
            return new QuoteOutcome(kind, null);
        }
    }

    public record TicketOutcome(boolean confirmed, String pnr, String supplierRef, String reason) {}

    public record HoldOutcome(boolean held, String holdId, BigDecimal value, String reason) {}

    public record PaymentOutcome(boolean authorized, String paymentId, String label, String declineReason) {}

    private Clients() {}
}
