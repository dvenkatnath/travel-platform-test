package com.travelplatform.srp.source;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.SupplierId;
import java.util.List;
import java.util.Optional;

/** Where net offers come from: the supplier gateway in production, a fixture in tests. */
public interface OfferSource {

    List<FareOffer> search(String tenant, FlightSearchRequest request);

    /**
     * The offer as the supplier prices it now, or empty when it is gone. The default searches
     * again, which suits fixtures; the gateway source asks the one supplier directly.
     */
    default Optional<FareOffer> reprice(String tenant, SupplierId supplier, String offerId, FlightSearchRequest request) {
        return search(tenant, request).stream()
                .filter(o -> o.supplierId().equals(supplier) && o.offerId().equals(offerId))
                .findFirst();
    }
}
