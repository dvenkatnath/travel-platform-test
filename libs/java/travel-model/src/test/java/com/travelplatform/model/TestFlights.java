package com.travelplatform.model;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

final class TestFlights {
    static final ZoneOffset IST = ZoneOffset.ofHoursMinutes(5, 30);

    static FlightSegment segment(String carrier, String number, String from, String to, String dep, String arr) {
        return new FlightSegment(carrier, number, AirportCode.of(from), AirportCode.of(to),
                OffsetDateTime.parse(dep + "+05:30"), OffsetDateTime.parse(arr + "+05:30"));
    }

    private TestFlights() {}
}
