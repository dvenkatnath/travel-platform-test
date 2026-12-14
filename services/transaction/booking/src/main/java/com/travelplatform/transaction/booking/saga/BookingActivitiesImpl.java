package com.travelplatform.transaction.booking.saga;

import com.travelplatform.tenancy.TenantContext;
import com.travelplatform.tenancy.TenantId;
import com.travelplatform.transaction.booking.clients.Clients;
import com.travelplatform.transaction.booking.store.Booking;
import com.travelplatform.transaction.booking.store.BookingStore;
import com.travelplatform.transaction.booking.store.FailureCode;
import com.travelplatform.transaction.booking.store.ReturnLeg;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Saga steps against the platform services, recording each result in the bank's database. */
@Component
public class BookingActivitiesImpl implements BookingActivities {

    private final BookingStore store;
    private final Clients.Pricing pricing;
    private final Clients.Supplier supplier;
    private final Clients.Loyalty loyalty;
    private final Clients.Payments payments;
    private final JsonMapper json;

    public BookingActivitiesImpl(BookingStore store, Clients.Pricing pricing, Clients.Supplier supplier,
                                 Clients.Loyalty loyalty, Clients.Payments payments, JsonMapper json) {
        this.store = store;
        this.pricing = pricing;
        this.supplier = supplier;
        this.loyalty = loyalty;
        this.payments = payments;
        this.json = json;
    }

    @Override
    public StepResult checkPrice(String tenant, String bookingId) {
        return inTenant(tenant, bookingId, b -> {
            Clients.QuoteOutcome outcome = pricing.quote(tenant, b.offerRef(), b.searchJson(), b.customerSegment(), b.eligibleFareTypes());
            if (outcome.kind() != Clients.QuoteOutcome.Kind.OK) {
                return StepResult.failed(FailureCode.FARE_GONE, outcome.kind().name());
            }
            Clients.Quote q = outcome.quote();
            store.recordQuote(bookingId, q.supplierId(), q.offerId(), q.segmentsJson(), q.fareFamily(), q.fareType(),
                    q.promotion(), q.sell(), q.net(), q.margin());
            if (q.sell().compareTo(b.expectedSell()) != 0) {
                return StepResult.failed(FailureCode.PRICE_CHANGED, "Was " + b.expectedSell().toPlainString() + ", now " + q.sell().toPlainString());
            }
            if (!b.roundTrip()) {
                return StepResult.success();
            }
            ReturnLeg leg = b.returnLeg();
            Clients.QuoteOutcome back = pricing.quote(tenant, leg.offerRef(), leg.searchJson(), b.customerSegment(), b.eligibleFareTypes());
            if (back.kind() != Clients.QuoteOutcome.Kind.OK) {
                return StepResult.failed(FailureCode.FARE_GONE, "Return: " + back.kind().name());
            }
            Clients.Quote r = back.quote();
            store.recordReturnQuote(bookingId, r.supplierId(), r.offerId(), r.segmentsJson(), r.fareFamily(), r.fareType(),
                    r.promotion(), r.sell(), r.net(), r.margin());
            if (r.sell().compareTo(leg.expectedSell()) != 0) {
                return StepResult.failed(FailureCode.PRICE_CHANGED,
                        "Return was " + leg.expectedSell().toPlainString() + ", now " + r.sell().toPlainString());
            }
            return StepResult.success();
        });
    }

    @Override
    public StepResult holdPoints(String tenant, String bookingId) {
        return inTenant(tenant, bookingId, b -> {
            if (b.pointsRequested() == 0) {
                return StepResult.success();
            }
            Clients.HoldOutcome hold = loyalty.hold(tenant, b.customerRef(), b.pointsRequested(), bookingId + ":points");
            if (!hold.held()) {
                return StepResult.failed(FailureCode.NOT_ENOUGH_POINTS, hold.reason());
            }
            store.recordPointsHold(bookingId, hold.holdId(), b.pointsRequested(), hold.value());
            if (hold.value().compareTo(b.totalSell()) > 0) {
                return StepResult.failed(FailureCode.TOO_MANY_POINTS, "Points worth " + hold.value().toPlainString());
            }
            return StepResult.success();
        });
    }

    @Override
    public StepResult authorizePayment(String tenant, String bookingId) {
        return inTenant(tenant, bookingId, b -> {
            BigDecimal card = b.totalSell().subtract(b.pointsValue());
            store.recordCardAmount(bookingId, card);
            if (card.signum() == 0) {
                return StepResult.success();
            }
            if (b.paymentToken() == null) {
                // Already authorised on an earlier attempt, which cleared the token.
                return b.paymentId() != null ? StepResult.success() : StepResult.failed(FailureCode.PAYMENT_DECLINED, "No payment method");
            }
            Clients.PaymentOutcome auth = payments.authorize(tenant, card, b.paymentMethodType(), b.paymentToken(),
                    bookingId + ":payment", bookingId);
            if (!auth.authorized()) {
                return StepResult.failed(FailureCode.PAYMENT_DECLINED, auth.declineReason());
            }
            store.recordPayment(bookingId, auth.paymentId(), auth.label());
            return StepResult.success();
        });
    }

    /**
     * Tickets the outbound flight, then the return one. Each leg is skipped if an earlier attempt
     * already ticketed it. If the return is refused, the step fails and the saga's undo cancels
     * the outbound ticket, so the customer never ends up with half a round trip.
     *
     * <p>A leg the airline has taken but not ticketed yet is recorded with its supplier reference
     * and no PNR; the step answers pending, and when the saga runs it again it asks the supplier
     * about that booking instead of booking again.
     */
    @Override
    public StepResult ticket(String tenant, String bookingId) {
        return inTenant(tenant, bookingId, b -> {
            if (b.pnr() == null) {
                Clients.TicketOutcome ticket = b.supplierRef() == null
                        ? supplier.book(tenant, b.supplierId(), b.offerId(), b.searchJson(), b.travellersJson(), b.contactJson(),
                                bookingId + ":ticket")
                        : supplier.status(tenant, b.supplierId(), b.supplierRef());
                if (ticket.pending()) {
                    store.recordPendingTicket(bookingId, ticket.supplierRef());
                    return StepResult.pending(ticket.reason());
                }
                if (!ticket.confirmed()) {
                    return StepResult.failed(FailureCode.AIRLINE_REJECTED, ticket.reason());
                }
                store.recordTicket(bookingId, ticket.pnr(), ticket.supplierRef(), !b.roundTrip());
            }
            if (!b.roundTrip() || b.returnLeg().pnr() != null) {
                return StepResult.success();
            }
            ReturnLeg leg = b.returnLeg();
            Clients.TicketOutcome back = leg.supplierRef() == null
                    ? supplier.book(tenant, leg.supplierId(), leg.offerId(), leg.searchJson(), b.travellersJson(), b.contactJson(),
                            bookingId + ":ticket-return")
                    : supplier.status(tenant, leg.supplierId(), leg.supplierRef());
            if (back.pending()) {
                store.recordPendingReturnTicket(bookingId, back.supplierRef());
                return StepResult.pending("Return: " + back.reason());
            }
            if (!back.confirmed()) {
                return StepResult.failed(FailureCode.AIRLINE_REJECTED, "Return: " + back.reason());
            }
            store.recordReturnTicket(bookingId, back.pnr(), back.supplierRef());
            return StepResult.success();
        });
    }

    @Override
    public void markNeedsAttention(String tenant, String bookingId) {
        run(tenant, bookingId, b -> store.markNeedsAttention(bookingId, event(tenant, b, "NEEDS_ATTENTION")));
    }

    @Override
    public void capturePayment(String tenant, String bookingId) {
        run(tenant, bookingId, b -> {
            if (b.paymentId() != null) {
                payments.capture(tenant, b.paymentId());
            }
        });
    }

    @Override
    public void commitPoints(String tenant, String bookingId) {
        run(tenant, bookingId, b -> {
            if (b.holdId() != null) {
                loyalty.commit(tenant, b.holdId());
            }
        });
    }

    @Override
    public void markConfirmed(String tenant, String bookingId) {
        run(tenant, bookingId, b -> store.markConfirmed(bookingId, event(tenant, b, "CONFIRMED")));
    }

    @Override
    public void releasePoints(String tenant, String bookingId) {
        run(tenant, bookingId, b -> {
            if (b.holdId() != null) {
                loyalty.release(tenant, b.holdId());
            }
        });
    }

    @Override
    public void voidPayment(String tenant, String bookingId) {
        run(tenant, bookingId, b -> {
            if (b.paymentId() != null) {
                payments.voidPayment(tenant, b.paymentId());
            }
        });
    }

    @Override
    public void cancelTicket(String tenant, String bookingId) {
        run(tenant, bookingId, b -> {
            if (b.supplierRef() != null) {
                supplier.cancel(tenant, b.supplierId(), b.supplierRef());
            }
            if (b.roundTrip() && b.returnLeg().supplierRef() != null) {
                supplier.cancel(tenant, b.returnLeg().supplierId(), b.returnLeg().supplierRef());
            }
        });
    }

    @Override
    public void markFailed(String tenant, String bookingId, String failureCode, String detail) {
        run(tenant, bookingId, b -> store.markFailed(bookingId, FailureCode.valueOf(failureCode), detail, event(tenant, b, "FAILED")));
    }

    /** Event payload without personal data: consumers look details up by id in the bank's database. */
    private String event(String tenant, Booking b, String status) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("tenant", tenant);
        event.put("bookingId", b.id());
        event.put("status", status);
        event.put("customerRef", b.customerRef());
        event.put("sell", b.totalSell() == null ? null : b.totalSell().toPlainString());
        event.put("roundTrip", b.roundTrip());
        event.put("pointsUsed", b.pointsUsed());
        return json.writeValueAsString(event);
    }

    private <T> T inTenant(String tenant, String bookingId, Function<Booking, T> step) {
        try (TenantContext.Scope ignored = TenantContext.open(TenantId.of(tenant))) {
            return step.apply(store.require(bookingId));
        }
    }

    private void run(String tenant, String bookingId, java.util.function.Consumer<Booking> step) {
        inTenant(tenant, bookingId, b -> {
            step.accept(b);
            return null;
        });
    }
}
