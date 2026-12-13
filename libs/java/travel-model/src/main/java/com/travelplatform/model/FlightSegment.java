package com.travelplatform.model;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.regex.Pattern;

/** One take-off and landing on one flight number. Times carry their airport's UTC offset. */
public record FlightSegment(
        String carrierCode,
        String flightNumber,
        AirportCode origin,
        AirportCode destination,
        OffsetDateTime departure,
        OffsetDateTime arrival) {

    private static final Pattern CARRIER = Pattern.compile("[A-Z0-9]{2}");
    private static final Pattern FLIGHT_NO = Pattern.compile("[0-9]{1,4}[A-Z]?");

    public FlightSegment {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(destination, "destination");
        Objects.requireNonNull(departure, "departure");
        Objects.requireNonNull(arrival, "arrival");
        if (carrierCode == null || !CARRIER.matcher(carrierCode).matches()) {
            throw new IllegalArgumentException("Invalid carrier code: " + carrierCode);
        }
        if (flightNumber == null || !FLIGHT_NO.matcher(flightNumber).matches()) {
            throw new IllegalArgumentException("Invalid flight number: " + flightNumber);
        }
        if (!arrival.isAfter(departure)) {
            throw new IllegalArgumentException("Arrival must be after departure");
        }
    }

    public Duration duration() {
        return Duration.between(departure, arrival);
    }

    /** Identity of the physical flight, the same whichever supplier sells it. */
    public String flightKey() {
        return carrierCode + flightNumber + "@" + origin + departure.toLocalDate();
    }
}
