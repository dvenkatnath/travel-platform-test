package com.travelplatform.connector.elkanio;

import com.travelplatform.connector.SupplierException;
import com.travelplatform.connector.SupplierException.Kind;
import com.travelplatform.model.SupplierId;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Talks HTTP to ELKANIO: swaps the refresh token for a short-lived access token (renewed a minute
 * before it expires) and sends JSON calls with it. Every failure becomes a {@link SupplierException}.
 */
final class ElkanioHttp {

    /** Renew the access token this long before ELKANIO says it expires. */
    private static final Duration TOKEN_MARGIN = Duration.ofSeconds(60);
    /** When ELKANIO gives no usable expiry, assume this. */
    private static final Duration DEFAULT_TOKEN_LIFE = Duration.ofMinutes(5);
    /** Never wait longer than this for one HTTP answer, whatever the caller's deadline. */
    private static final Duration MAX_CALL = Duration.ofSeconds(30);

    private final SupplierId supplier;
    private final ElkanioSettings settings;
    private final HttpClient http;
    private final Clock clock;
    final JsonMapper json = JsonMapper.builder().build();

    private String accessToken;
    private Instant accessTokenRenewAt = Instant.MIN;

    ElkanioHttp(SupplierId supplier, ElkanioSettings settings, HttpClient http, Clock clock) {
        this.supplier = supplier;
        this.settings = settings;
        this.http = http;
        this.clock = clock;
    }

    ObjectNode object() {
        return json.createObjectNode();
    }

    JsonNode post(String path, JsonNode body, Instant deadline) {
        return send(path, "POST", body, deadline, true);
    }

    JsonNode get(String path, Instant deadline) {
        return send(path, "GET", null, deadline, true);
    }

    private JsonNode send(String path, String method, JsonNode body, Instant deadline, boolean retryOnAuth) {
        String token = accessToken(deadline);
        HttpResponse<String> response = exchange(path, method, body, "Bearer " + token, deadline);
        if ((response.statusCode() == 401) && retryOnAuth) {
            invalidateToken(token);
            return send(path, method, body, deadline, false);
        }
        return parse(path, response);
    }

    private synchronized void invalidateToken(String token) {
        if (token.equals(accessToken)) {
            accessToken = null;
            accessTokenRenewAt = Instant.MIN;
        }
    }

    private synchronized String accessToken(Instant deadline) {
        Instant now = clock.instant();
        if (accessToken != null && now.isBefore(accessTokenRenewAt)) {
            return accessToken;
        }
        ObjectNode body = object().put("refresh", settings.refreshToken());
        HttpResponse<String> response = exchange("/auth/token/refresh", "POST", body, null, deadline);
        if (response.statusCode() == 400 || response.statusCode() == 401) {
            throw fail(Kind.UNAVAILABLE, "ELKANIO refused the refresh token (expired or wrong): " + errorText(response));
        }
        if (response.statusCode() == 403) {
            throw fail(Kind.UNAVAILABLE, "ELKANIO does not allow this server's IP address: " + errorText(response));
        }
        JsonNode token = parse("/auth/token/refresh", response);
        String access = token.path("access").asString("");
        if (access.isBlank()) {
            throw fail(Kind.INVALID_RESPONSE, "Token answer without an access token");
        }
        accessToken = access;
        accessTokenRenewAt = expiry(token.path("expires_at").asString(""), now).minus(TOKEN_MARGIN);
        return accessToken;
    }

    private static Instant expiry(String expiresAt, Instant now) {
        try {
            BigDecimal seconds = new BigDecimal(expiresAt.strip());
            Instant at = Instant.ofEpochMilli(seconds.movePointRight(3).longValue());
            return at.isAfter(now) ? at : now.plus(DEFAULT_TOKEN_LIFE);
        } catch (NumberFormatException e) {
            return now.plus(DEFAULT_TOKEN_LIFE);
        }
    }

    private HttpResponse<String> exchange(String path, String method, JsonNode body, String authorization, Instant deadline) {
        Duration left = Duration.between(clock.instant(), deadline);
        if (left.isNegative() || left.isZero()) {
            throw fail(Kind.TIMEOUT, "No time left before the deadline for " + path);
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(settings.baseUri() + path))
                .timeout(left.compareTo(MAX_CALL) > 0 ? MAX_CALL : left)
                .header("Accept", "application/json");
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 500) {
                throw fail(Kind.UNAVAILABLE, "HTTP " + response.statusCode() + " from " + path + ": " + errorText(response));
            }
            return response;
        } catch (HttpTimeoutException e) {
            throw fail(Kind.TIMEOUT, "No answer from " + path + " in time", e);
        } catch (IOException e) {
            throw fail(Kind.UNAVAILABLE, "Could not reach ELKANIO for " + path + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fail(Kind.TIMEOUT, "Interrupted while calling " + path, e);
        }
    }

    private JsonNode parse(String path, HttpResponse<String> response) {
        if (response.statusCode() == 403) {
            throw fail(Kind.UNAVAILABLE, "ELKANIO refused " + path + " (HTTP 403): " + errorText(response));
        }
        try {
            JsonNode node = json.readTree(response.body() == null || response.body().isBlank() ? "{}" : response.body());
            // 4xx answers carry a JSON body with the reason; callers decide whether it is a business outcome.
            return node;
        } catch (JacksonException e) {
            throw fail(Kind.INVALID_RESPONSE, "Not JSON from " + path + " (HTTP " + response.statusCode() + ")", e);
        }
    }

    private String errorText(HttpResponse<String> response) {
        String body = response.body() == null ? "" : response.body().strip();
        try {
            JsonNode node = json.readTree(body.isEmpty() ? "{}" : body);
            String error = node.path("error").asString("");
            if (!error.isBlank()) return error;
            String info = node.path("info").asString("");
            if (!info.isBlank()) return info;
        } catch (JacksonException ignored) {
            // fall through to the raw text
        }
        return body.length() > 200 ? body.substring(0, 200) : body;
    }

    /** Sleeps between polls without passing the deadline. */
    void pause(Instant deadline) {
        long ms = Math.min(settings.pollInterval().toMillis(), Duration.between(clock.instant(), deadline).toMillis());
        if (ms <= 0) return;
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fail(Kind.TIMEOUT, "Interrupted while waiting for ELKANIO", e);
        }
    }

    Instant now() {
        return clock.instant();
    }

    SupplierException fail(Kind kind, String message) {
        return new SupplierException(supplier, kind, message);
    }

    SupplierException fail(Kind kind, String message, Throwable cause) {
        return new SupplierException(supplier, kind, message, cause);
    }
}
