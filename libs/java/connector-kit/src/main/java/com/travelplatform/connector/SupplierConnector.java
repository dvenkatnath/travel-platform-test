package com.travelplatform.connector;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.SupplierId;
import java.util.List;
import java.util.Optional;

/**
 * One supplier, behind the canonical model. Implementations must be thread-safe and must not
 * block past {@link SupplierCall#deadline()}; the gateway also enforces it from outside.
 */
public interface SupplierConnector {

    ConnectorDescriptor descriptor();

    default SupplierId id() {
        return descriptor().id();
    }

    /**
     * Flight offers for the request. An empty list means "no flights", not an error.
     *
     * @throws SupplierException when the supplier failed or answered with something unusable
     */
    List<FareOffer> searchFlights(FlightSearchRequest request, SupplierCall call);

    /**
     * Re-checks an offer before booking. Empty when the fare is gone; otherwise the current
     * offer, whose price may differ from the one shown in results.
     */
    Optional<FareOffer> reprice(String offerId, FlightSearchRequest originalRequest, SupplierCall call);

    /**
     * Books an offer. Must be idempotent on {@link BookingRequest#idempotencyKey()}: a retry with
     * the same key returns the first answer and never books twice.
     *
     * @throws SupplierException when the supplier failed; the saga may retry with the same key
     */
    SupplierBooking book(BookingRequest request, SupplierCall call);

    /**
     * Cancels a booking this connector made, as compensation when a later saga step fails.
     * Cancelling an already cancelled booking is not an error.
     */
    void cancel(String supplierRef, SupplierCall call);
}
