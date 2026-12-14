package com.travelplatform.transaction.booking.store;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bookings in the current tenant's database. Every call needs a tenant in
 * {@link com.travelplatform.tenancy.TenantContext}; without one there is no connection.
 */
@Repository
public class BookingStore {

    private final JdbcClient jdbc;
    private final Clock clock;

    public BookingStore(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void create(NewBooking b) {
        Timestamp now = now();
        jdbc.sql("""
                INSERT INTO booking.bookings (id, customer_ref, customer_segment, eligible_fare_types, status, step, offer_ref,
                    search_json, expected_sell, points_requested, payment_method_type, payment_token, travellers_json,
                    contact_json, return_offer_ref, return_search_json, return_expected_sell, created_at, updated_at)
                VALUES (:id, :customer, :segment, :fareTypes, 'PENDING', 'RECEIVED', :offerRef, :search, :expected, :points,
                    :methodType, :token, :travellers, :contact, :returnOfferRef, :returnSearch, :returnExpected, :now, :now)""")
                .param("id", b.id()).param("customer", b.customerRef()).param("segment", b.customerSegment())
                .param("fareTypes", String.join(",", b.eligibleFareTypes())).param("offerRef", b.offerRef())
                .param("search", b.searchJson()).param("expected", b.expectedSell()).param("points", b.pointsRequested())
                .param("methodType", b.paymentMethodType()).param("token", b.paymentToken())
                .param("travellers", b.travellersJson()).param("contact", b.contactJson())
                .param("returnOfferRef", b.returnLeg() == null ? null : b.returnLeg().offerRef())
                .param("returnSearch", b.returnLeg() == null ? null : b.returnLeg().searchJson())
                .param("returnExpected", b.returnLeg() == null ? null : b.returnLeg().expectedSell())
                .param("now", now)
                .update();
    }

    public Optional<Booking> find(String id) {
        return jdbc.sql("SELECT * FROM booking.bookings WHERE id = :id").param("id", id).query(BookingStore::map).optional();
    }

    public Booking require(String id) {
        return find(id).orElseThrow(() -> new IllegalStateException("No booking " + id));
    }

    public List<Booking> forCustomer(String customerRef, int limit) {
        return jdbc.sql("SELECT * FROM booking.bookings WHERE customer_ref = :c ORDER BY created_at DESC LIMIT :limit")
                .param("c", customerRef).param("limit", limit).query(BookingStore::map).list();
    }

    public void recordQuote(String id, String supplierId, String offerId, String itineraryJson, String fareFamily,
                            String fareType, String promotion, BigDecimal sell, BigDecimal net, BigDecimal margin) {
        jdbc.sql("""
                UPDATE booking.bookings SET supplier_id = :supplier, offer_id = :offer, itinerary_json = :itinerary,
                    fare_family = :family, fare_type = :fareType, promotion = :promo, sell = :sell, net = :net, margin = :margin,
                    step = 'PRICE_CHECKED', updated_at = :now WHERE id = :id""")
                .param("supplier", supplierId).param("offer", offerId).param("itinerary", itineraryJson)
                .param("family", fareFamily).param("fareType", fareType).param("promo", promotion).param("sell", sell)
                .param("net", net).param("margin", margin).param("now", now()).param("id", id)
                .update();
    }

    public void recordReturnQuote(String id, String supplierId, String offerId, String itineraryJson, String fareFamily,
                                  String fareType, String promotion, BigDecimal sell, BigDecimal net, BigDecimal margin) {
        jdbc.sql("""
                UPDATE booking.bookings SET return_supplier_id = :supplier, return_offer_id = :offer,
                    return_itinerary_json = :itinerary, return_fare_family = :family, return_fare_type = :fareType,
                    return_promotion = :promo, return_sell = :sell, return_net = :net, return_margin = :margin,
                    updated_at = :now WHERE id = :id""")
                .param("supplier", supplierId).param("offer", offerId).param("itinerary", itineraryJson)
                .param("family", fareFamily).param("fareType", fareType).param("promo", promotion).param("sell", sell)
                .param("net", net).param("margin", margin).param("now", now()).param("id", id)
                .update();
    }

    public void recordPointsHold(String id, String holdId, long points, BigDecimal value) {
        jdbc.sql("""
                UPDATE booking.bookings SET hold_id = :hold, points_used = :points, points_value = :value, step = 'POINTS_HELD',
                    updated_at = :now WHERE id = :id""")
                .param("hold", holdId).param("points", points).param("value", value).param("now", now()).param("id", id)
                .update();
    }

    public void recordCardAmount(String id, BigDecimal cardAmount) {
        jdbc.sql("UPDATE booking.bookings SET card_amount = :amount, updated_at = :now WHERE id = :id")
                .param("amount", cardAmount).param("now", now()).param("id", id).update();
    }

    /** Stores the authorisation and forgets the payment token: it is not needed again. */
    public void recordPayment(String id, String paymentId, String label) {
        jdbc.sql("""
                UPDATE booking.bookings SET payment_id = :payment, payment_label = :label, payment_token = NULL,
                    step = 'PAYMENT_AUTHORIZED', updated_at = :now WHERE id = :id""")
                .param("payment", paymentId).param("label", label).param("now", now()).param("id", id)
                .update();
    }

    /** The outbound leg's ticket. A round trip is TICKETED once its return leg is too. */
    public void recordTicket(String id, String pnr, String supplierRef, boolean lastLeg) {
        jdbc.sql("UPDATE booking.bookings SET pnr = :pnr, supplier_ref = :ref, step = :step, updated_at = :now WHERE id = :id")
                .param("pnr", pnr).param("ref", supplierRef).param("step", lastLeg ? "TICKETED" : "PAYMENT_AUTHORIZED")
                .param("now", now()).param("id", id).update();
    }

    /** The airline has the outbound booking but has not ticketed it yet. */
    public void recordPendingTicket(String id, String supplierRef) {
        jdbc.sql("UPDATE booking.bookings SET supplier_ref = :ref, step = 'TICKET_PENDING', updated_at = :now WHERE id = :id")
                .param("ref", supplierRef).param("now", now()).param("id", id).update();
    }

    /** The airline has the return booking but has not ticketed it yet. */
    public void recordPendingReturnTicket(String id, String supplierRef) {
        jdbc.sql("UPDATE booking.bookings SET return_supplier_ref = :ref, step = 'TICKET_PENDING', updated_at = :now WHERE id = :id")
                .param("ref", supplierRef).param("now", now()).param("id", id).update();
    }

    /** Ticketing has not settled after the saga's longest wait: an operator must look. */
    @Transactional
    public void markNeedsAttention(String id, String eventPayload) {
        outbox(id, "booking.needs_attention", eventPayload);
    }

    public void recordReturnTicket(String id, String pnr, String supplierRef) {
        jdbc.sql("""
                UPDATE booking.bookings SET return_pnr = :pnr, return_supplier_ref = :ref, step = 'TICKETED', updated_at = :now
                WHERE id = :id""")
                .param("pnr", pnr).param("ref", supplierRef).param("now", now()).param("id", id).update();
    }

    @Transactional
    public void markConfirmed(String id, String eventPayload) {
        jdbc.sql("UPDATE booking.bookings SET status = 'CONFIRMED', step = 'DONE', updated_at = :now WHERE id = :id AND status = 'PENDING'")
                .param("now", now()).param("id", id).update();
        outbox(id, "booking.confirmed", eventPayload);
    }

    @Transactional
    public void markFailed(String id, FailureCode code, String detail, String eventPayload) {
        jdbc.sql("""
                UPDATE booking.bookings SET status = 'FAILED', step = 'UNDONE', failure_code = :code, failure_message = :detail,
                    payment_token = NULL, updated_at = :now WHERE id = :id AND status = 'PENDING'""")
                .param("code", code.name()).param("detail", detail == null ? null : detail.substring(0, Math.min(300, detail.length())))
                .param("now", now()).param("id", id)
                .update();
        outbox(id, "booking.failed", eventPayload);
    }

    /** Unpublished events, oldest first, for the outbox publisher. */
    public List<String> pendingEvents(int limit) {
        return jdbc.sql("SELECT event_type FROM booking.outbox WHERE published_at IS NULL ORDER BY id LIMIT :limit")
                .param("limit", limit).query(String.class).list();
    }

    private void outbox(String id, String type, String payload) {
        jdbc.sql("INSERT INTO booking.outbox (aggregate_id, event_type, payload, created_at) VALUES (:id, :type, :payload, :now)")
                .param("id", id).param("type", type).param("payload", payload).param("now", now()).update();
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }

    private static Booking map(ResultSet rs, int row) throws SQLException {
        String failure = rs.getString("failure_code");
        String fareTypes = rs.getString("eligible_fare_types");
        return new Booking(
                rs.getString("id"), rs.getString("customer_ref"), rs.getString("customer_segment"),
                fareTypes == null || fareTypes.isBlank() ? List.of() : Arrays.asList(fareTypes.split(",")),
                BookingStatus.valueOf(rs.getString("status")), BookingStep.valueOf(rs.getString("step")),
                rs.getString("offer_ref"), rs.getString("search_json"), rs.getBigDecimal("expected_sell"),
                rs.getString("currency"), rs.getLong("points_requested"), rs.getString("payment_method_type"),
                rs.getString("payment_token"), rs.getString("travellers_json"), rs.getString("contact_json"),
                rs.getString("supplier_id"), rs.getString("offer_id"), rs.getString("itinerary_json"),
                rs.getString("fare_family"), rs.getString("fare_type"), rs.getString("promotion"),
                rs.getBigDecimal("sell"), rs.getBigDecimal("net"), rs.getBigDecimal("margin"),
                rs.getLong("points_used"), rs.getBigDecimal("points_value"), rs.getBigDecimal("card_amount"),
                rs.getString("hold_id"), rs.getString("payment_id"), rs.getString("payment_label"),
                rs.getString("pnr"), rs.getString("supplier_ref"),
                failure == null ? null : FailureCode.valueOf(failure), rs.getString("failure_message"),
                instant(rs, "created_at"), instant(rs, "updated_at"), returnLeg(rs));
    }

    private static ReturnLeg returnLeg(ResultSet rs) throws SQLException {
        String offerRef = rs.getString("return_offer_ref");
        if (offerRef == null) {
            return null;
        }
        return new ReturnLeg(offerRef, rs.getString("return_search_json"), rs.getBigDecimal("return_expected_sell"),
                rs.getString("return_supplier_id"), rs.getString("return_offer_id"), rs.getString("return_itinerary_json"),
                rs.getString("return_fare_family"), rs.getString("return_fare_type"), rs.getString("return_promotion"),
                rs.getBigDecimal("return_sell"), rs.getBigDecimal("return_net"), rs.getBigDecimal("return_margin"),
                rs.getString("return_pnr"), rs.getString("return_supplier_ref"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}
