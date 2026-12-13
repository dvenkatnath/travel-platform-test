package com.travelplatform.model;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** A customer's flight search, independent of any supplier's API. */
public record FlightSearchRequest(
        AirportCode origin,
        AirportCode destination,
        LocalDate departureDate,
        Optional<LocalDate> returnDate,
        PassengerMix passengers,
        CabinClass cabin) {

    public FlightSearchRequest {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(departureDate, "departureDate");
        Objects.requireNonNull(returnDate, "returnDate");
        Objects.requireNonNull(passengers, "passengers");
        Objects.requireNonNull(cabin, "cabin");
        if (origin.equals(destination)) {
            throw new IllegalArgumentException("Origin and destination must differ");
        }
        if (returnDate.isPresent() && returnDate.get().isBefore(departureDate)) {
            throw new IllegalArgumentException("Return date is before departure date");
        }
    }

    public static FlightSearchRequest oneWay(String from, String to, LocalDate date, PassengerMix pax) {
        return new FlightSearchRequest(AirportCode.of(from), AirportCode.of(to), date, Optional.empty(), pax, CabinClass.ECONOMY);
    }

    public boolean isRoundTrip() {
        return returnDate.isPresent();
    }
}
