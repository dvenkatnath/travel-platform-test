package com.travelplatform.connector.aerticket;

import com.travelplatform.model.FareType;
import com.travelplatform.model.SupplierId;
import java.net.URI;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * How to reach AerTicket and what to sell through it.
 *
 * @param baseUrl       API root including {@code /api}, e.g. {@code https://dev-booking.elkanio.com/api}
 * @param refreshToken  the account's refresh token, used when the bank has no AerTicket account of
 *                      its own (a bank's own token arrives in {@code SupplierCall.credentials()})
 * @param fareTypes     our fare types mapped to AerTicket's {@code internal_name} from
 *                      {@code GET /flights/fare-types}; each one is a separate AerTicket search.
 *                      Must include {@link FareType#PUBLISHED}.
 * @param pollInterval  pause between polls of search results and ticketing status
 */
public record AerTicketSettings(SupplierId supplierId, URI baseUrl, String refreshToken,
                                Map<FareType, String> fareTypes, Duration pollInterval) {

    /** Key of a bank's own refresh token in {@code SupplierCall.credentials()}. */
    public static final String REFRESH_TOKEN = "refreshToken";

    public static final SupplierId DEFAULT_ID = new SupplierId("aerticket");

    /**
     * AerTicket's standard fare type names as documented; an account may have fewer switched on,
     * which {@code GET /flights/fare-types} shows.
     */
    public static Map<FareType, String> standardFareTypes() {
        Map<FareType, String> names = new EnumMap<>(FareType.class);
        names.put(FareType.PUBLISHED, "Regular");
        names.put(FareType.STUDENT, "Student");
        names.put(FareType.SENIOR_CITIZEN, "Senior Citizen");
        names.put(FareType.ARMED_FORCES, "Armed Force");
        return names;
    }

    public AerTicketSettings {
        Objects.requireNonNull(supplierId, "supplierId");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(pollInterval, "pollInterval");
        fareTypes = Map.copyOf(fareTypes);
        if (!fareTypes.containsKey(FareType.PUBLISHED)) {
            throw new IllegalArgumentException("AerTicket fare types must include PUBLISHED");
        }
        if (pollInterval.isNegative() || pollInterval.isZero()) {
            throw new IllegalArgumentException("pollInterval must be positive");
        }
        String url = baseUrl.toString();
        if (url.endsWith("/")) {
            baseUrl = URI.create(url.substring(0, url.length() - 1));
        }
    }

    public static AerTicketSettings of(URI baseUrl, String refreshToken) {
        return new AerTicketSettings(DEFAULT_ID, baseUrl, refreshToken, standardFareTypes(), Duration.ofMillis(700));
    }

    @Override
    public String toString() {
        // Never print the token.
        return "AerTicketSettings[supplierId=" + supplierId + ", baseUrl=" + baseUrl + ", fareTypes=" + fareTypes.keySet() + "]";
    }
}
