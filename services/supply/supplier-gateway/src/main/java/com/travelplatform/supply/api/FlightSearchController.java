package com.travelplatform.supply.api;

import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.supply.api.OfferViews.SearchView;
import com.travelplatform.supply.enablement.SupplierEnablementStore;
import com.travelplatform.supply.search.FlightSearchService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Raw multi-supplier search. Called by the search and SRP layer (M3), never by customers: offers
 * here are net supplier prices before markup, promotions and ranking.
 */
@RestController
@RequestMapping("/api/v1/flights")
class FlightSearchController {

    static final String TENANT_HEADER = "X-Tenant-Id";

    record SearchRequest(@NotNull String origin, @NotNull String destination, @NotNull LocalDate departureDate,
                         LocalDate returnDate, Integer adults, Integer children, Integer infants, CabinClass cabin) {
        FlightSearchRequest toDomain() {
            if (returnDate != null) {
                throw new IllegalArgumentException("Round trips are searched as two one-way searches until M3");
            }
            return new FlightSearchRequest(AirportCode.of(origin), AirportCode.of(destination), departureDate,
                    Optional.empty(),
                    new PassengerMix(adults == null ? 1 : adults, children == null ? 0 : children, infants == null ? 0 : infants),
                    cabin == null ? CabinClass.ECONOMY : cabin);
        }
    }

    private final FlightSearchService search;
    private final SupplierEnablementStore enablement;

    FlightSearchController(FlightSearchService search, SupplierEnablementStore enablement) {
        this.search = search;
        this.enablement = enablement;
    }

    @PostMapping("/search")
    SearchView search(@RequestHeader(TENANT_HEADER) String tenant, @Valid @RequestBody SearchRequest request) {
        String checked = Tenants.require(tenant, enablement);
        return SearchView.of(search.search(checked, request.toDomain()));
    }
}
