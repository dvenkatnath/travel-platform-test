package com.travelplatform.srp.api;

import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.srp.SrpService;
import com.travelplatform.srp.api.ResultViews.MoneyView;
import com.travelplatform.srp.api.ResultViews.ResultsView;
import com.travelplatform.srp.api.ResultViews.SimulationSide;
import com.travelplatform.srp.api.ResultViews.SimulationView;
import com.travelplatform.srp.engine.SortOrder;
import com.travelplatform.srp.policy.CustomerContext;
import com.travelplatform.srp.policy.SrpPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.travelplatform.model.SupplierId;

/**
 * Results for the customer BFF, and policy read, write and simulation for the console BFF.
 * The customer context comes from the BFF, which builds it from the bank's SSO token.
 */
@RestController
@RequestMapping("/api/v1")
class SrpController {

    private static final Pattern TENANT = Pattern.compile("[a-z][a-z0-9-]{1,30}");

    record Search(@NotNull String origin, @NotNull String destination, @NotNull LocalDate departureDate,
                  Integer adults, Integer children, Integer infants, CabinClass cabin) {
        FlightSearchRequest toDomain() {
            return new FlightSearchRequest(AirportCode.of(origin), AirportCode.of(destination), departureDate, Optional.empty(),
                    new PassengerMix(adults == null ? 1 : adults, children == null ? 0 : children, infants == null ? 0 : infants),
                    cabin == null ? CabinClass.ECONOMY : cabin);
        }
    }

    record Customer(String segment, Set<FareType> eligibleFareTypes) {
        CustomerContext toDomain() {
            return new CustomerContext(segment, eligibleFareTypes);
        }
    }

    record ResultsRequest(@NotNull @Valid Search search, Customer customer, SortOrder sort) {}

    record QuoteRequest(@NotNull String offerRef, @NotNull @Valid Search search, Customer customer) {}

    record SimulateRequest(@NotNull SrpPolicy policy, @NotNull @Valid Search search, Customer customer) {}

    private final SrpService service;

    SrpController(SrpService service) {
        this.service = service;
    }

    @PostMapping("/flights/results")
    ResultsView results(@RequestHeader("X-Tenant-Id") String tenant, @Valid @RequestBody ResultsRequest request) {
        return ResultsView.of(service.results(checked(tenant), request.search().toDomain(), customer(request.customer()),
                request.sort() == null ? SortOrder.RECOMMENDED : request.sort()));
    }

    /** 200 with the checkout price, 410 when the fare is gone, 403 when the customer may not buy it. */
    @PostMapping("/flights/quote")
    ResponseEntity<ResultViews.QuoteView> quote(@RequestHeader("X-Tenant-Id") String tenant, @Valid @RequestBody QuoteRequest request) {
        String[] ref = ResultViews.decodeOfferRef(request.offerRef());
        return service.quote(checked(tenant), new SupplierId(ref[0]), ref[1], request.search().toDomain(), customer(request.customer()))
                .map(q -> ResponseEntity.ok(ResultViews.QuoteView.of(q)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.GONE).build());
    }

    @GetMapping("/tenants/{tenant}/srp/policy")
    SrpPolicy policy(@PathVariable String tenant) {
        return service.policy(checked(tenant));
    }

    @PutMapping("/tenants/{tenant}/srp/policy")
    SrpPolicy savePolicy(@PathVariable String tenant, @RequestBody SrpPolicy policy) {
        return service.savePolicy(checked(tenant), Objects.requireNonNull(policy, "policy"));
    }

    @PostMapping("/tenants/{tenant}/srp/simulate")
    SimulationView simulate(@PathVariable String tenant, @Valid @RequestBody SimulateRequest request) {
        SrpService.Simulation sim = service.simulate(checked(tenant), request.policy(), request.search().toDomain(),
                customer(request.customer()));
        boolean changed = sim.current().topPick() != null && sim.draft().topPick() != null
                && !sim.current().topPick().journeyKey().equals(sim.draft().topPick().journeyKey());
        return new SimulationView(SimulationSide.of(sim.current()), SimulationSide.of(sim.draft()), changed,
                MoneyView.of(sim.draft().stats().totalMarginOfShownFromFares().minus(sim.current().stats().totalMarginOfShownFromFares())));
    }

    private static CustomerContext customer(Customer customer) {
        return customer == null ? CustomerContext.standard() : customer.toDomain();
    }

    private static String checked(String tenant) {
        if (tenant == null || !TENANT.matcher(tenant).matches()) {
            throw new SrpService.UnknownTenantException();
        }
        return tenant;
    }
}
