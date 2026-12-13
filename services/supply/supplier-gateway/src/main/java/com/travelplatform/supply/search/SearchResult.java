package com.travelplatform.supply.search;

import com.travelplatform.model.FareOffer;
import java.util.List;

/** Every offer from every supplier that answered in time, cheapest first, plus how each supplier did. */
public record SearchResult(List<FareOffer> offers, List<SupplierOutcome> suppliers) {

    public SearchResult {
        offers = List.copyOf(offers);
        suppliers = List.copyOf(suppliers);
    }
}
