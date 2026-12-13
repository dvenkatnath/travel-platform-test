package com.travelplatform.srp;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.SupplierId;
import com.travelplatform.srp.engine.PricedFare;
import com.travelplatform.srp.engine.SortOrder;
import com.travelplatform.srp.engine.SrpEngine;
import com.travelplatform.srp.engine.SrpResult;
import com.travelplatform.srp.policy.CustomerContext;
import com.travelplatform.srp.policy.SrpPolicy;
import com.travelplatform.srp.source.OfferSource;
import com.travelplatform.srp.store.PolicyStore;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

@Service
public class SrpService {

    /** Current and draft results for the same offers, so the console can compare them side by side. */
    public record Simulation(SrpResult current, SrpResult draft) {}

    public static class UnknownTenantException extends RuntimeException {
        public UnknownTenantException() {
            super("Tenant cannot be served");
        }
    }

    private final OfferSource offers;
    private final PolicyStore policies;
    private final Clock clock;
    private final SrpEngine engine = new SrpEngine();

    public SrpService(OfferSource offers, PolicyStore policies, Clock clock) {
        this.offers = offers;
        this.policies = policies;
        this.clock = clock;
    }

    public SrpResult results(String tenant, FlightSearchRequest request, CustomerContext customer, SortOrder sort) {
        SrpPolicy policy = policy(tenant);
        return engine.decide(offers.search(tenant, request), policy, customer, sort, LocalDate.now(clock));
    }

    /** The chosen offer, re-priced by its supplier and priced by this bank's policy; empty when the fare is gone. */
    public Optional<PricedFare> quote(String tenant, SupplierId supplier, String offerId, FlightSearchRequest request,
                                      CustomerContext customer) {
        SrpPolicy policy = policy(tenant);
        return offers.reprice(tenant, supplier, offerId, request)
                .map(offer -> engine.quote(offer, policy, customer, LocalDate.now(clock)));
    }

    public Simulation simulate(String tenant, SrpPolicy draft, FlightSearchRequest request, CustomerContext customer) {
        SrpPolicy current = policy(tenant);
        List<FareOffer> sameOffers = offers.search(tenant, request);
        LocalDate today = LocalDate.now(clock);
        return new Simulation(
                engine.decide(sameOffers, current, customer, SortOrder.RECOMMENDED, today),
                engine.decide(sameOffers, draft, customer, SortOrder.RECOMMENDED, today));
    }

    public SrpPolicy policy(String tenant) {
        return policies.find(tenant).orElseThrow(UnknownTenantException::new);
    }

    public SrpPolicy savePolicy(String tenant, SrpPolicy policy) {
        policy(tenant);
        policies.save(tenant, policy);
        return policy;
    }
}
