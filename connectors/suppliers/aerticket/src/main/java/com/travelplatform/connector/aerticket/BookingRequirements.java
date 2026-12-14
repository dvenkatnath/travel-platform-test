package com.travelplatform.connector.aerticket;

import com.travelplatform.model.PaxType;
import com.travelplatform.model.Traveller;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * Checks the travellers against what AerTicket says this booking needs ({@code air_validations}
 * and {@code itinerary_validations} from Get Updated Pricing), before we create the booking.
 *
 * <p>Our app collects names, title or gender, date of birth for children and infants, and
 * nationality. Anything more (passport, PAN, GST, address, eligibility documents, mandatory
 * seats or meals) we cannot send yet, so such a booking is turned down up front with a reason,
 * instead of failing at the airline after payment.
 */
final class BookingRequirements {

    private static final Map<String, String> UNSUPPORTED = Map.ofEntries(
            Map.entry("isAdtPPN", "passport details"), Map.entry("isChdPPN", "passport details"),
            Map.entry("isInfPPN", "passport details"), Map.entry("isAdtPPED", "passport details"),
            Map.entry("isChdPPED", "passport details"), Map.entry("isInfPPED", "passport details"),
            Map.entry("isAdtPPID", "passport details"), Map.entry("isChdPPID", "passport details"),
            Map.entry("isInfPPID", "passport details"), Map.entry("isAdtPICC", "passport details"),
            Map.entry("isChdPICC", "passport details"), Map.entry("isInfPICC", "passport details"),
            Map.entry("isAdtPan", "PAN"), Map.entry("isChdPan", "PAN"), Map.entry("isInfPan", "PAN"),
            Map.entry("isGST", "GST details"), Map.entry("isAddrM", "a postal address"),
            Map.entry("isEC", "an emergency contact"), Map.entry("isffnM", "a frequent flyer number"),
            Map.entry("document_mandatory", "an eligibility document (such as a student or senior citizen ID)"));

    /** A reason the customer can read, when this booking needs something we cannot provide. */
    static Optional<String> missing(JsonNode pricing, List<Traveller> travellers) {
        JsonNode air = pricing.path("air_validations");
        for (Map.Entry<String, String> rule : UNSUPPORTED.entrySet()) {
            if (air.path(rule.getKey()).asBoolean(false)) {
                return Optional.of("The airline needs " + rule.getValue() + " for this fare, which we can't collect yet. Please pick another fare.");
            }
        }
        for (Map.Entry<String, JsonNode> itinerary : pricing.path("itinerary_validations").properties()) {
            JsonNode v = itinerary.getValue();
            if (v.path("is_meal_mandatory").asBoolean(false) || v.path("is_seat_mandatory").asBoolean(false)
                    || v.path("is_baggage_mandatory").asBoolean(false)) {
                return Optional.of("The airline needs a seat, meal or bag chosen for this fare, which we can't do yet. Please pick another fare.");
            }
        }
        for (Traveller t : travellers) {
            if (t.effectiveGender().isEmpty()) {
                return Optional.of("Please choose a title or gender for every traveller.");
            }
            if (t.type() == PaxType.ADULT && t.dateOfBirth() == null && air.path("is_adultDOB").asBoolean(false)) {
                return Optional.of("The airline needs a date of birth for every adult on this fare.");
            }
            if (t.type() == PaxType.CHILD && t.dateOfBirth() == null && air.path("is_childDOB").asBoolean(false)) {
                return Optional.of("The airline needs a date of birth for every child.");
            }
        }
        if (air.path("isNat").asBoolean(false)) {
            for (Traveller t : travellers) {
                if (t.nationality() == null) {
                    return Optional.of("The airline needs every traveller's nationality.");
                }
                // Foreign nationals on Indian domestic flights also need passport details (MHA rule).
                if (!"IN".equals(t.nationality()) && needsAnything(air.path("pp_info"))) {
                    return Optional.of("The airline needs passport details for travellers who are not Indian nationals, which we can't collect yet.");
                }
            }
        }
        return Optional.empty();
    }

    private static boolean needsAnything(JsonNode ppInfo) {
        for (Map.Entry<String, JsonNode> field : ppInfo.properties()) {
            if (field.getValue().asBoolean(false)) {
                return true;
            }
        }
        return false;
    }

    private BookingRequirements() {}
}
