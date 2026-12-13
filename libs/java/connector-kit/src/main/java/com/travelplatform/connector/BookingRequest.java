package com.travelplatform.connector;

import com.travelplatform.model.Contact;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Traveller;
import java.util.List;
import java.util.Objects;

/**
 * Book one offer for the given travellers.
 *
 * @param idempotencyKey the same key must never create a second booking; the saga retries with it
 */
public record BookingRequest(String offerId, FlightSearchRequest search, List<Traveller> travellers, Contact contact,
                             String idempotencyKey) {

    public BookingRequest {
        Objects.requireNonNull(offerId, "offerId");
        Objects.requireNonNull(search, "search");
        Objects.requireNonNull(contact, "contact");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        travellers = List.copyOf(travellers);
        if (travellers.size() != search.passengers().total()) {
            throw new IllegalArgumentException("One traveller per passenger in the search");
        }
    }
}
