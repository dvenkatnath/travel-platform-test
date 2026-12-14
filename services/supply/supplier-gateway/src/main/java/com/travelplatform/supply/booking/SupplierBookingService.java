package com.travelplatform.supply.booking;

import com.travelplatform.connector.BookingRequest;
import com.travelplatform.connector.SupplierBooking;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.SupplierId;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import com.travelplatform.supply.search.ConnectorRegistry;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Re-price, book and cancel with one named supplier. Unlike search there is no fan-out: the
 * booking saga already knows which supplier's offer the customer chose.
 */
@Service
public class SupplierBookingService {

    /** Booking calls get longer than searches: airlines can take a while to ticket. */
    static final Duration BOOKING_BUDGET = Duration.ofSeconds(30);
    static final Duration REPRICE_BUDGET = Duration.ofSeconds(5);

    private final ConnectorRegistry registry;
    private final SupplierEnablementStore enablement;
    private final Clock clock;

    public SupplierBookingService(ConnectorRegistry registry, SupplierEnablementStore enablement, Clock clock) {
        this.registry = registry;
        this.enablement = enablement;
        this.clock = clock;
    }

    public Optional<FareOffer> reprice(String tenant, SupplierId supplier, String offerId, FlightSearchRequest search) {
        return guarded(enabled(tenant, supplier), c -> c.reprice(offerId, search, call(tenant, REPRICE_BUDGET)));
    }

    public SupplierBooking book(String tenant, SupplierId supplier, BookingRequest request) {
        return guarded(enabled(tenant, supplier), c -> c.book(request, call(tenant, BOOKING_BUDGET)));
    }

    /**
     * Asks again about a booking the supplier answered as pending. Works even when the bank has
     * since switched the supplier off: the booking exists either way.
     */
    public SupplierBooking check(String tenant, SupplierId supplier, String supplierRef) {
        ConnectorRegistry.Entry entry = entry(supplier);
        return entry.connector().checkBooking(supplierRef, call(tenant, BOOKING_BUDGET));
    }

    /** Cancels even when the bank has since switched the supplier off: compensation must always run. */
    public void cancel(String tenant, SupplierId supplier, String supplierRef) {
        // No circuit breaker here: a cancel is attempted even while the supplier looks unhealthy.
        entry(supplier).connector().cancel(supplierRef, call(tenant, BOOKING_BUDGET));
    }

    private ConnectorRegistry.Entry enabled(String tenant, SupplierId supplier) {
        if (!enablement.enabledSuppliers(tenant).contains(supplier)) {
            throw new SupplierNotAvailableException(supplier);
        }
        return entry(supplier);
    }

    private ConnectorRegistry.Entry entry(SupplierId supplier) {
        return registry.find(supplier).orElseThrow(() -> new SupplierNotAvailableException(supplier));
    }

    /** Runs a call through the supplier's circuit breaker, so booking failures count like search failures. */
    private static <T> T guarded(ConnectorRegistry.Entry entry, Function<SupplierConnector, T> action) {
        if (!entry.breaker().tryAcquire()) {
            throw new SupplierException(entry.connector().id(), SupplierException.Kind.UNAVAILABLE, "Circuit open");
        }
        try {
            T result = action.apply(entry.connector());
            entry.breaker().onSuccess();
            return result;
        } catch (SupplierException e) {
            entry.breaker().onFailure();
            throw e;
        }
    }

    private SupplierCall call(String tenant, Duration budget) {
        return new SupplierCall(tenant, Map.of(), clock.instant().plus(budget), UUID.randomUUID().toString());
    }

    /** The supplier is not deployed here or is switched off for this bank. */
    public static final class SupplierNotAvailableException extends RuntimeException {
        public SupplierNotAvailableException(SupplierId supplier) {
            super(supplier.value() + " is not available for this bank");
        }
    }
}
