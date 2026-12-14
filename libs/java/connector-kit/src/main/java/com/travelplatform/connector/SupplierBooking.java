package com.travelplatform.connector;

import com.travelplatform.model.Money;
import java.util.Objects;

/**
 * The supplier's answer to a booking. A rejection (fare sold out, price moved) is a normal
 * business outcome, not a {@link SupplierException}.
 *
 * <p>{@link Status#PENDING} means the supplier has taken the booking but the airline has not
 * answered yet. Nothing may be undone then, because the ticket may still be issued: the caller
 * asks again with {@link SupplierConnector#checkBooking} until it is confirmed or rejected.
 *
 * @param pnr         airline booking reference the customer sees; null unless confirmed
 * @param supplierRef the supplier's own id for the booking, used to check and cancel it; set when
 *                    confirmed or pending
 * @param netCharged  what the supplier charges us; null unless confirmed
 */
public record SupplierBooking(Status status, String pnr, String supplierRef, Money netCharged, String reason) {

    public enum Status { CONFIRMED, PENDING, REJECTED }

    public SupplierBooking {
        Objects.requireNonNull(status, "status");
        if (status == Status.CONFIRMED) {
            Objects.requireNonNull(pnr, "pnr");
            Objects.requireNonNull(supplierRef, "supplierRef");
            Objects.requireNonNull(netCharged, "netCharged");
        }
        if (status == Status.PENDING) {
            Objects.requireNonNull(supplierRef, "supplierRef");
        }
    }

    public static SupplierBooking confirmed(String pnr, String supplierRef, Money netCharged) {
        return new SupplierBooking(Status.CONFIRMED, pnr, supplierRef, netCharged, null);
    }

    /** The airline has not answered yet; ask again with {@link SupplierConnector#checkBooking}. */
    public static SupplierBooking pending(String supplierRef, String reason) {
        return new SupplierBooking(Status.PENDING, null, supplierRef, null, reason);
    }

    public static SupplierBooking rejected(String reason) {
        return new SupplierBooking(Status.REJECTED, null, null, null, reason);
    }

    public boolean isConfirmed() {
        return status == Status.CONFIRMED;
    }

    public boolean isPending() {
        return status == Status.PENDING;
    }
}
