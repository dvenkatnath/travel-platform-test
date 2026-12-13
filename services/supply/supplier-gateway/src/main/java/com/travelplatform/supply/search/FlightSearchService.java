package com.travelplatform.supply.search;

import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.SupplierId;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Fans one flight search out to every supplier the bank has switched on, in parallel, and
 * answers within the search budget with whatever came back. A slow or failing supplier costs
 * the customer at most the budget, never an error page.
 */
@Service
public class FlightSearchService implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(FlightSearchService.class);

    private final ConnectorRegistry registry;
    private final SupplierEnablementStore enablement;
    private final GatewayProperties properties;
    private final Clock clock;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public FlightSearchService(ConnectorRegistry registry, SupplierEnablementStore enablement,
                               GatewayProperties properties, Clock clock) {
        this.registry = registry;
        this.enablement = enablement;
        this.properties = properties;
        this.clock = clock;
    }

    public SearchResult search(String tenant, FlightSearchRequest request) {
        Instant deadline = clock.instant().plus(properties.searchBudget());
        String traceId = UUID.randomUUID().toString();
        List<SupplierOutcome> outcomes = new ArrayList<>();
        List<Call> calls = new ArrayList<>();

        for (SupplierId id : enablement.enabledSuppliers(tenant)) {
            ConnectorRegistry.Entry entry = registry.find(id).orElse(null);
            if (entry == null) {
                continue; // switched on for the bank but not deployed here; the console flags it
            }
            if (!entry.breaker().tryAcquire()) {
                outcomes.add(new SupplierOutcome(id, SupplierOutcome.Status.SKIPPED_CIRCUIT_OPEN, 0, 0, "circuit open"));
                continue;
            }
            SupplierCall call = new SupplierCall(tenant, Map.of(), deadline, traceId);
            long started = System.nanoTime();
            calls.add(new Call(entry, started, executor.submit(() -> entry.connector().searchFlights(request, call))));
        }

        List<FareOffer> offers = new ArrayList<>();
        for (Call call : calls) {
            SupplierId id = call.entry.connector().id();
            try {
                long waitMs = Math.max(0, Duration.between(clock.instant(), deadline).toMillis());
                List<FareOffer> supplierOffers = call.future.get(waitMs, TimeUnit.MILLISECONDS);
                offers.addAll(supplierOffers);
                call.entry.breaker().onSuccess();
                outcomes.add(new SupplierOutcome(id, SupplierOutcome.Status.OK, supplierOffers.size(), call.elapsedMs(), null));
            } catch (TimeoutException e) {
                call.future.cancel(true);
                call.entry.breaker().onFailure();
                outcomes.add(new SupplierOutcome(id, SupplierOutcome.Status.TIMEOUT, 0, call.elapsedMs(), "no answer within budget"));
            } catch (ExecutionException e) {
                call.entry.breaker().onFailure();
                SupplierOutcome.Status status = e.getCause() instanceof SupplierException se
                        && se.kind() == SupplierException.Kind.TIMEOUT
                        ? SupplierOutcome.Status.TIMEOUT : SupplierOutcome.Status.ERROR;
                log.warn("Supplier {} failed for trace {}: {}", id, traceId, e.getCause().getMessage());
                outcomes.add(new SupplierOutcome(id, status, 0, call.elapsedMs(), e.getCause().getMessage()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                call.future.cancel(true);
                outcomes.add(new SupplierOutcome(id, SupplierOutcome.Status.ERROR, 0, call.elapsedMs(), "interrupted"));
            }
        }
        offers.sort(Comparator.comparing(o -> o.price().netTotal()));
        return new SearchResult(offers, outcomes);
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }

    private record Call(ConnectorRegistry.Entry entry, long startedNanos, Future<List<FareOffer>> future) {
        long elapsedMs() {
            return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
        }
    }
}
