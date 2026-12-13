package com.travelplatform.model;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/** The segments of one journey direction, in flying order. */
public record Itinerary(List<FlightSegment> segments) {

    public Itinerary {
        segments = List.copyOf(segments);
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("An itinerary needs at least one segment");
        }
        for (int i = 1; i < segments.size(); i++) {
            FlightSegment previous = segments.get(i - 1);
            FlightSegment next = segments.get(i);
            if (!previous.destination().equals(next.origin())) {
                throw new IllegalArgumentException("Segments are not connected at " + previous.destination());
            }
            if (!next.departure().isAfter(previous.arrival())) {
                throw new IllegalArgumentException("Connection departs before the previous segment lands");
            }
        }
    }

    public AirportCode origin() {
        return segments.getFirst().origin();
    }

    public AirportCode destination() {
        return segments.getLast().destination();
    }

    public int stops() {
        return segments.size() - 1;
    }

    /** Door-to-door time from first departure to last arrival, including layovers. */
    public Duration totalDuration() {
        return Duration.between(segments.getFirst().departure(), segments.getLast().arrival());
    }

    /**
     * Key that is equal for the same flights sold by different suppliers. The search service uses
     * it to de-duplicate offers so the SRP can compare suppliers on the same journey.
     */
    public String journeyKey() {
        return segments.stream().map(FlightSegment::flightKey).collect(Collectors.joining(">"));
    }
}
