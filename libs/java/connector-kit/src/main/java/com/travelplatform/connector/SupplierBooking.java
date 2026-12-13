package com.travelplatform.connector;

import com.travelplatform.model.Money;
import java.util.Objects;

/**
 * The supplier's answer to a booking. A rejection (fare sold out, price moved) is a normal
 * business outcome, not a {@link SupplierException}.
 *
 * @param pnr         airline booking reference the customer sees; null unless confirmed
 * @param supplierRef the supplier's own id for the booking, used to cancel it
 * @param netCharged  what the supplier charges us; null unless confirmed
 */
public record SupplierBooking(Status status, String pnr, String supplierRef, Money netCharged, String reason) {

    public enum Status { CONFIRMED, REJECTED }

    public SupplierBooking {
        Objects.requireNonNull(status, "status");
        if (status == Status.CONFIRMED) {
            Objects.requireNonNull(pnr, "pnr");
            Objects.requireNonNull(supplierRef, "supplierRef");
            Objects.requireNonNull(netCharged, "netCharged");
        }
    }

    public static SupplierBooking confirmed(String pnr, String supplierRef, Money netCharged) {
        return new SupplierBooking(Status.CONFIRMED, pnr, supplierRef, netCharged, null);
    }

    public static SupplierBooking rejected(String reason) {
        return new SupplierBooking(Status.REJECTED, null, null, null, reason);
    }

    public boolean isConfirmed() {
        return status == Status.CONFIRMED;
    }
}
