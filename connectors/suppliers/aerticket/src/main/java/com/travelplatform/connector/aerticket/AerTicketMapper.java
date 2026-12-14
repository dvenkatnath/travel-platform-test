package com.travelplatform.connector.aerticket;

import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.Contact;
import com.travelplatform.model.FareBreakdown;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Gender;
import com.travelplatform.model.Itinerary;
import com.travelplatform.model.Money;
import com.travelplatform.model.PassengerMix;
import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.MissingNode;
import tools.jackson.databind.node.ObjectNode;

/** Translation between AerTicket's JSON and the canonical model. No HTTP here. */
final class AerTicketMapper {

    static final DateTimeFormatter TRAVEL_DATE = DateTimeFormatter.ofPattern("dd-MM-yyyy");
    private static final DateTimeFormatter BOOKING_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'00:00:00.000'Z'");
    private static final Pattern KG = Pattern.compile("(\\d+)\\s*(?i:kg)");
    private static final Pattern DIGITS = Pattern.compile("[0-9]{1,4}[A-Z]?");

    /** A field that AerTicket fills with a placeholder rather than leaving empty. */
    private static boolean blank(String value) {
        return value == null || value.isBlank() || "N/A".equalsIgnoreCase(value.strip());
    }

    // ---- search request ----

    static String cabin(CabinClass cabin) {
        return switch (cabin) {
            case ECONOMY -> "Economy";
            case PREMIUM_ECONOMY -> "Premium Economy";
            case BUSINESS -> "Business Class";
            case FIRST -> "First Class";
        };
    }

    static void searchBody(ObjectNode body, FlightSearchRequest request, String fareTypeName) {
        body.put("journey_type", "One Way");
        ArrayNode journeys = body.putArray("journey_details");
        journeys.addObject()
                .put("source_city", request.origin().value())
                .put("destination_city", request.destination().value())
                .put("travel_date", request.departureDate().format(TRAVEL_DATE));
        PassengerMix pax = request.passengers();
        body.putObject("passenger_details")
                .put("adults", pax.adults())
                .put("children", pax.children())
                .put("infants", pax.infants());
        body.put("cabin_class", cabin(request.cabin()));
        body.put("fare_type", fareTypeName);
        body.putArray("preffered_airline"); // sic: AerTicket's spelling
        body.put("is_direct_flight", false);
        body.put("combinational", false);
    }

    // ---- flights ----

    /**
     * The legs of one trip as our itinerary, or empty when a leg cannot be represented (an
     * airport we cannot place in a time zone, a malformed flight number).
     */
    static Optional<Itinerary> itinerary(JsonNode legs) {
        if (!legs.isArray() || legs.isEmpty()) {
            return Optional.empty();
        }
        List<FlightSegment> segments = new ArrayList<>();
        for (JsonNode leg : legs) {
            Optional<FlightSegment> segment = segment(leg);
            if (segment.isEmpty()) {
                return Optional.empty();
            }
            segments.add(segment.get());
        }
        try {
            return Optional.of(new Itinerary(segments));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Optional<FlightSegment> segment(JsonNode leg) {
        try {
            String carrier = leg.path("airlineCode").asString("").strip().toUpperCase(Locale.ROOT);
            String number = leg.path("flightNumber").asString("").strip().toUpperCase(Locale.ROOT);
            if (!DIGITS.matcher(number).matches()) {
                return Optional.empty();
            }
            JsonNode dep = leg.path("departure");
            JsonNode arr = leg.path("arrival");
            Optional<ZoneId> depZone = AirportZones.zone(dep.path("airportCode").asString(null), dep.path("countryCode").asString(null));
            Optional<ZoneId> arrZone = AirportZones.zone(arr.path("airportCode").asString(null), arr.path("countryCode").asString(null));
            if (depZone.isEmpty() || arrZone.isEmpty()) {
                return Optional.empty();
            }
            LocalDateTime departs = LocalDateTime.parse(dep.path("departureDatetime").asString());
            LocalDateTime arrives = LocalDateTime.parse(arr.path("arrivalDatetime").asString());
            return Optional.of(new FlightSegment(carrier, number,
                    AirportCode.of(dep.path("airportCode").asString()), AirportCode.of(arr.path("airportCode").asString()),
                    departs.atZone(depZone.get()).toOffsetDateTime(), arrives.atZone(arrZone.get()).toOffsetDateTime()));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /** Flight designators of an itinerary, e.g. ["6E6269"], as kept in {@link OfferRef}. */
    static List<String> designators(Itinerary itinerary) {
        return itinerary.segments().stream().map(s -> s.carrierCode() + s.flightNumber()).toList();
    }

    /** The legs of the (single) trip in a result, whatever its trip key is called. */
    static JsonNode tripLegs(JsonNode flightSegments) {
        for (Map.Entry<String, JsonNode> trip : flightSegments.properties()) {
            return trip.getValue();
        }
        return MissingNode.getInstance();
    }

    static int seatsLeft(JsonNode legs) {
        int min = Integer.MAX_VALUE;
        for (JsonNode leg : legs) {
            if (leg.path("seatsRemaining").isNumber()) {
                min = Math.min(min, leg.path("seatsRemaining").asInt());
            }
        }
        return min == Integer.MAX_VALUE ? -1 : Math.max(min, 0);
    }

    /** "15 Kg (01 Piece only)" is 15; "N/A" or anything unreadable is 0. */
    static int checkedBaggageKg(JsonNode defaultBaggage) {
        for (Map.Entry<String, JsonNode> trip : defaultBaggage.properties()) {
            Matcher m = KG.matcher(trip.getValue().path("checkInBag").asString(""));
            return m.find() ? Integer.parseInt(m.group(1)) : 0;
        }
        return 0;
    }

    // ---- money ----

    static BigDecimal decimal(JsonNode value) {
        if (value.isNumber()) {
            return value.decimalValue();
        }
        if (value.isString() && !value.asString().isBlank()) {
            try {
                return new BigDecimal(value.asString().strip());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /**
     * Our price for AerTicket's fare. What we pay is the offered fare (published fare less the
     * discount AerTicket passes on), so the discount comes off the base fare and taxes stay as
     * filed.
     */
    static Optional<FareBreakdown> price(BigDecimal offered, BigDecimal taxes) {
        if (offered == null || offered.signum() <= 0) {
            return Optional.empty();
        }
        BigDecimal tax = taxes == null || taxes.signum() < 0 ? BigDecimal.ZERO : taxes.min(offered);
        return Optional.of(new FareBreakdown(new Money(offered.subtract(tax), Money.INR), new Money(tax, Money.INR), Money.inr(0)));
    }

    /**
     * Total taxes from a per-passenger-type fare breakdown. The docs do not say whether the
     * amounts are per passenger or per type, so we check which reading adds up to the published
     * fare and use that one.
     */
    static BigDecimal taxes(JsonNode breakdown, BigDecimal published, PassengerMix pax) {
        BigDecimal perTypeTax = BigDecimal.ZERO;
        BigDecimal perTypeTotal = BigDecimal.ZERO;
        BigDecimal perPaxTax = BigDecimal.ZERO;
        for (JsonNode row : breakdown) {
            BigDecimal base = decimal(row.path("baseFare"));
            BigDecimal tax = decimal(row.path("tax"));
            if (base == null || tax == null) {
                return null;
            }
            int count = switch (row.path("passengerType").asString("").toLowerCase(Locale.ROOT)) {
                case "adults", "adult" -> pax.adults();
                case "children", "child" -> pax.children();
                case "infants", "infant" -> pax.infants();
                default -> 1;
            };
            perTypeTax = perTypeTax.add(tax);
            perTypeTotal = perTypeTotal.add(base).add(tax);
            perPaxTax = perPaxTax.add(tax.multiply(BigDecimal.valueOf(count)));
        }
        if (published != null && perTypeTotal.subtract(published).abs().compareTo(BigDecimal.ONE) <= 0) {
            return perTypeTax;
        }
        return perPaxTax;
    }

    // ---- booking ----

    /** AerTicket's passenger type names in a booking (they differ from the search's). */
    private static String paxType(PaxType type) {
        return switch (type) {
            case ADULT -> "adults";
            case CHILD -> "child";
            case INFANT -> "infant";
        };
    }

    /** AerTicket's title rules: Mr / Mrs or Ms for adults, Master / Miss for children and infants. */
    static String title(Traveller t, Gender gender) {
        if (t.type() == PaxType.ADULT) {
            if (gender == Gender.MALE) {
                return "Mr";
            }
            return "Mrs".equalsIgnoreCase(t.title()) ? "Mrs" : "Ms";
        }
        return gender == Gender.MALE ? "Master" : "Miss";
    }

    static void paxDetails(ArrayNode out, List<Traveller> travellers) {
        for (Traveller t : travellers) {
            Gender gender = t.effectiveGender().orElseThrow();
            ObjectNode p = out.addObject()
                    .put("type", paxType(t.type()))
                    .put("title", title(t, gender))
                    .put("firstName", t.firstName())
                    .put("lastName", t.lastName())
                    .put("gender", gender == Gender.MALE ? "Male" : "Female");
            if (t.dateOfBirth() != null) {
                p.put("dob", t.dateOfBirth().format(BOOKING_DATE));
            }
            if (t.nationality() != null) {
                p.put("nationality", t.nationality());
            }
        }
    }

    /** "+91 90000 00000" as {phoneCode "+91", phone "9000000000"}; numbers without a code are Indian. */
    static void contact(ObjectNode out, Contact contact) {
        String raw = contact.phone().strip();
        String code = "+91";
        String number = raw;
        if (raw.startsWith("+")) {
            int space = raw.indexOf(' ');
            if (raw.startsWith("+91")) {
                number = raw.substring(3);
            } else if (space > 0) {
                code = raw.substring(0, space);
                number = raw.substring(space + 1);
            } else {
                code = raw.substring(0, Math.min(3, raw.length()));
                number = raw.substring(code.length());
            }
        }
        out.put("phoneCode", code);
        out.put("phone", number.replaceAll("[^0-9]", ""));
        out.put("email", contact.email());
    }

    static Optional<String> pnr(JsonNode itineraryDetails) {
        for (String field : new String[] {"airline_pnr", "gds_pnr"}) {
            String value = itineraryDetails.path(field).asString(null);
            if (!blank(value)) {
                return Optional.of(value.strip());
            }
        }
        return Optional.empty();
    }

    static boolean isBlank(String value) {
        return blank(value);
    }

    private AerTicketMapper() {}
}
