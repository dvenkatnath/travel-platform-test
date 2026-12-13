package com.travelplatform.connector.mock;

import com.travelplatform.model.AirportCode;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Itinerary;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A deterministic day of flights on a domestic route, flown by fictional airlines. Every mock
 * supplier sees the same schedule for the same route and date, so the same flight shows up from
 * several suppliers at different prices, exactly the situation the SRP layer has to resolve.
 */
final class MockSchedule {

    /** Fictional airlines for demos. Codes are placeholders, not real carrier assignments. */
    static final List<String[]> AIRLINES = List.of(
            new String[] {"K7", "Kestrel Air"},
            new String[] {"M9", "Monsoon Airways"},
            new String[] {"L5", "Lotus Jet"},
            new String[] {"Q3", "Peacock Air"});

    private static final List<String> HUBS = List.of("DEL", "BOM", "BLR", "HYD");
    private static final ZoneOffset IST = ZoneOffset.ofHoursMinutes(5, 30);

    /** A scheduled journey plus its market base fare per adult, in rupees. */
    record ScheduledFlight(Itinerary itinerary, long marketFarePerAdult, int index) {}

    static List<ScheduledFlight> flights(AirportCode origin, AirportCode destination, LocalDate date) {
        Random random = new Random(seed(origin, destination, date));
        int routeMinutes = 70 + Math.floorMod((origin.value() + destination.value()).hashCode(), 120);
        long routeBaseFare = 2800 + routeMinutes * 28L;
        int count = 10 + random.nextInt(6);
        List<ScheduledFlight> flights = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String carrier = AIRLINES.get(random.nextInt(AIRLINES.size()))[0];
            LocalTime departs = LocalTime.of(5, 0).plusMinutes(random.nextInt(17 * 60) / 5 * 5L);
            OffsetDateTime departure = OffsetDateTime.of(date, departs, IST);
            String hub = HUBS.get(random.nextInt(HUBS.size()));
            boolean connecting = random.nextInt(4) == 0 && !hub.equals(origin.value()) && !hub.equals(destination.value());
            int flightNo = 100 + random.nextInt(8900);
            // Morning and evening peaks cost more; overnight and midday less.
            double timeOfDay = departs.getHour() < 9 || departs.getHour() >= 18 ? 1.15 : 0.95;
            long fare = Math.round(routeBaseFare * timeOfDay * (0.85 + random.nextDouble() * 0.4));
            Itinerary itinerary;
            if (connecting) {
                AirportCode via = AirportCode.of(hub);
                int leg1 = routeMinutes / 2 + 30 + random.nextInt(30);
                int layover = 60 + random.nextInt(120);
                int leg2 = routeMinutes / 2 + 30 + random.nextInt(30);
                OffsetDateTime land1 = departure.plusMinutes(leg1);
                OffsetDateTime depart2 = land1.plusMinutes(layover);
                itinerary = new Itinerary(List.of(
                        new FlightSegment(carrier, String.valueOf(flightNo), origin, via, departure, land1),
                        new FlightSegment(carrier, String.valueOf(flightNo + 1), via, destination, depart2, depart2.plusMinutes(leg2))));
                fare = Math.round(fare * 0.88);
            } else {
                int minutes = routeMinutes + random.nextInt(25);
                itinerary = new Itinerary(List.of(
                        new FlightSegment(carrier, String.valueOf(flightNo), origin, destination, departure, departure.plusMinutes(minutes))));
            }
            flights.add(new ScheduledFlight(itinerary, fare, i));
        }
        return flights;
    }

    private static long seed(AirportCode origin, AirportCode destination, LocalDate date) {
        return (origin.value() + ">" + destination.value() + "@" + date).hashCode() * 31L + 17;
    }

    private MockSchedule() {}
}
