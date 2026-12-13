package com.travelplatform.srp.source;

import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FlightSearchRequest;
import java.util.List;

/** Where net offers come from: the supplier gateway in production, a fixture in tests. */
public interface OfferSource {

    List<FareOffer> search(String tenant, FlightSearchRequest request);
}
