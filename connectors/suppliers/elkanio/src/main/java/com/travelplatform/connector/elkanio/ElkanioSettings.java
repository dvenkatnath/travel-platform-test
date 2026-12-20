package com.travelplatform.connector.elkanio;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;

/**
 * How to reach one ELKANIO account.
 *
 * @param baseUri       API root, such as {@code https://dev-booking.elkanio.com/api} (test) or the live one
 * @param refreshToken  the long-lived refresh token ELKANIO issued for the account; a secret, never logged
 * @param fareType      the account's fare type {@code internal_name} from {@code GET /flights/fare-types}
 * @param nationality   two-letter country code sent for travellers (the platform serves Indian banks)
 * @param pollInterval  pause between polls of search results and purchase status
 * @param paymentMode   how ELKANIO is paid for a ticket: {@code Wallet} (account credit) for this platform
 */
public record ElkanioSettings(URI baseUri, String refreshToken, String fareType, String nationality,
                              Duration pollInterval, String paymentMode) {

    public static final URI TEST_BASE_URI = URI.create("https://dev-booking.elkanio.com/api");

    public ElkanioSettings {
        Objects.requireNonNull(baseUri, "baseUri");
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalArgumentException("ELKANIO refresh token is required");
        }
        refreshToken = refreshToken.strip();
        fareType = blankToDefault(fareType, "Regular");
        nationality = blankToDefault(nationality, "IN");
        pollInterval = pollInterval == null ? Duration.ofMillis(800) : pollInterval;
        paymentMode = blankToDefault(paymentMode, "Wallet");
        String root = baseUri.toString();
        if (root.endsWith("/")) {
            baseUri = URI.create(root.substring(0, root.length() - 1));
        }
    }

    public static ElkanioSettings of(String baseUri, String refreshToken) {
        return new ElkanioSettings(baseUri == null || baseUri.isBlank() ? TEST_BASE_URI : URI.create(baseUri.strip()),
                refreshToken, null, null, null, null);
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    @Override
    public String toString() {
        // Never print the token.
        return "ElkanioSettings[baseUri=" + baseUri + ", fareType=" + fareType + "]";
    }
}
