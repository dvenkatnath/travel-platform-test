package com.travelplatform.srp.engine;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Plain-language reasons for the top pick, shown under it so customers can trust the ranking. */
final class Explainer {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    static List<String> reasons(JourneyOption top, JourneyOption cheapest, JourneyOption fastest) {
        List<String> reasons = new ArrayList<>();
        BigDecimal extra = top.from().sell().amount().subtract(cheapest.from().sell().amount());
        long minutes = top.itinerary().totalDuration().toMinutes();
        long cheapestMinutes = cheapest.itinerary().totalDuration().toMinutes();

        if (top == cheapest) {
            reasons.add("Lowest fare on this route");
        } else {
            reasons.add("Only ₹" + extra.toBigInteger() + " more than the lowest fare");
        }
        if (top == fastest) {
            reasons.add("Fastest option, " + hoursAndMinutes(minutes));
        } else if (cheapestMinutes - minutes >= 15) {
            reasons.add(hoursAndMinutes(cheapestMinutes - minutes) + " quicker than the lowest fare");
        }
        if (top.itinerary().stops() == 0 && cheapest.itinerary().stops() > 0) {
            reasons.add("Non-stop");
        }
        int hour = top.itinerary().segments().getFirst().departure().getHour();
        if (reasons.size() < 3 && hour >= 7 && hour < 21) {
            reasons.add("Departs at a convenient " + top.itinerary().segments().getFirst().departure().format(TIME));
        }
        top.fares().stream().filter(PricedFare::discounted).findFirst()
                .ifPresent(f -> reasons.add(f.promotion().label()));
        return reasons.stream().limit(3).toList();
    }

    private static String hoursAndMinutes(long totalMinutes) {
        long h = totalMinutes / 60;
        long m = totalMinutes % 60;
        return h == 0 ? m + " min" : m == 0 ? h + " h" : h + " h " + m + " min";
    }

    private Explainer() {}
}
