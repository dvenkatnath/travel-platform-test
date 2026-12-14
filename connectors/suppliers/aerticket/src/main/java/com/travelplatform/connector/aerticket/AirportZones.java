package com.travelplatform.connector.aerticket;

import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

/**
 * AerTicket gives local departure and arrival times without a UTC offset. Our model needs the
 * offset (to order connections and compute durations), so we look the zone up from the airport's
 * country, or from the airport itself in countries that span several zones. An offer whose
 * airport we cannot place is skipped rather than shown with a wrong time.
 */
final class AirportZones {

    /** Countries with a single time zone that Indian travellers commonly fly to. */
    private static final Map<String, String> BY_COUNTRY = Map.ofEntries(
            Map.entry("IN", "Asia/Kolkata"), Map.entry("AE", "Asia/Dubai"), Map.entry("QA", "Asia/Qatar"),
            Map.entry("OM", "Asia/Muscat"), Map.entry("SA", "Asia/Riyadh"), Map.entry("KW", "Asia/Kuwait"),
            Map.entry("BH", "Asia/Bahrain"), Map.entry("SG", "Asia/Singapore"), Map.entry("TH", "Asia/Bangkok"),
            Map.entry("MY", "Asia/Kuala_Lumpur"), Map.entry("LK", "Asia/Colombo"), Map.entry("NP", "Asia/Kathmandu"),
            Map.entry("BD", "Asia/Dhaka"), Map.entry("MV", "Indian/Maldives"), Map.entry("BT", "Asia/Thimphu"),
            Map.entry("HK", "Asia/Hong_Kong"), Map.entry("JP", "Asia/Tokyo"), Map.entry("CN", "Asia/Shanghai"),
            Map.entry("KR", "Asia/Seoul"), Map.entry("VN", "Asia/Ho_Chi_Minh"), Map.entry("PH", "Asia/Manila"),
            Map.entry("GB", "Europe/London"), Map.entry("IE", "Europe/Dublin"), Map.entry("FR", "Europe/Paris"),
            Map.entry("DE", "Europe/Berlin"), Map.entry("NL", "Europe/Amsterdam"), Map.entry("BE", "Europe/Brussels"),
            Map.entry("CH", "Europe/Zurich"), Map.entry("AT", "Europe/Vienna"), Map.entry("IT", "Europe/Rome"),
            Map.entry("ES", "Europe/Madrid"), Map.entry("TR", "Europe/Istanbul"), Map.entry("GR", "Europe/Athens"),
            Map.entry("FI", "Europe/Helsinki"), Map.entry("DK", "Europe/Copenhagen"), Map.entry("SE", "Europe/Stockholm"),
            Map.entry("NO", "Europe/Oslo"), Map.entry("PL", "Europe/Warsaw"), Map.entry("CZ", "Europe/Prague"),
            Map.entry("EG", "Africa/Cairo"), Map.entry("KE", "Africa/Nairobi"), Map.entry("ZA", "Africa/Johannesburg"),
            Map.entry("ET", "Africa/Addis_Ababa"), Map.entry("MU", "Indian/Mauritius"), Map.entry("NZ", "Pacific/Auckland"),
            Map.entry("UZ", "Asia/Tashkent"), Map.entry("AZ", "Asia/Baku"), Map.entry("GE", "Asia/Tbilisi"));

    /** Airports in countries with more than one zone. */
    private static final Map<String, String> BY_AIRPORT = Map.ofEntries(
            Map.entry("JFK", "America/New_York"), Map.entry("EWR", "America/New_York"), Map.entry("IAD", "America/New_York"),
            Map.entry("BOS", "America/New_York"), Map.entry("ATL", "America/New_York"), Map.entry("MIA", "America/New_York"),
            Map.entry("ORD", "America/Chicago"), Map.entry("DFW", "America/Chicago"), Map.entry("IAH", "America/Chicago"),
            Map.entry("DEN", "America/Denver"), Map.entry("SFO", "America/Los_Angeles"), Map.entry("LAX", "America/Los_Angeles"),
            Map.entry("SEA", "America/Los_Angeles"), Map.entry("YYZ", "America/Toronto"), Map.entry("YUL", "America/Toronto"),
            Map.entry("YVR", "America/Vancouver"), Map.entry("YYC", "America/Edmonton"),
            Map.entry("SYD", "Australia/Sydney"), Map.entry("MEL", "Australia/Melbourne"), Map.entry("BNE", "Australia/Brisbane"),
            Map.entry("PER", "Australia/Perth"), Map.entry("ADL", "Australia/Adelaide"),
            Map.entry("CGK", "Asia/Jakarta"), Map.entry("DPS", "Asia/Makassar"), Map.entry("SVO", "Europe/Moscow"),
            Map.entry("DME", "Europe/Moscow"), Map.entry("GRU", "America/Sao_Paulo"), Map.entry("MEX", "America/Mexico_City"));

    static Optional<ZoneId> zone(String airportCode, String countryCode) {
        String id = airportCode == null ? null : BY_AIRPORT.get(airportCode);
        if (id == null && countryCode != null) {
            id = BY_COUNTRY.get(countryCode);
        }
        return Optional.ofNullable(id).map(ZoneId::of);
    }

    private AirportZones() {}
}
