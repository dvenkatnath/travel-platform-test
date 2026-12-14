package com.travelplatform.connector.aerticket;

import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * HTTP access to AerTicket: bearer tokens from the refresh token, JSON in and out, and AerTicket's
 * failures turned into {@link SupplierException}s. Business answers (a 400 with a reason, a
 * {@code status: false}) come back as a {@link Reply} for the connector to interpret.
 */
final class AerTicketApi {

    /** No single call may take longer than this, whatever the caller's deadline. */
    private static final Duration MAX_CALL = Duration.ofSeconds(30);
    /** Refresh the access token this long before AerTicket says it expires. */
    private static final Duration TOKEN_EARLY = Duration.ofSeconds(60);

    /** One answer from AerTicket that was not a transport or server failure. */
    record Reply(int status, JsonNode body) {

        boolean ok() {
            return status / 100 == 2;
        }

        /** AerTicket marks a session as unusable with {@code response_meta_data.session_break}. */
        boolean sessionBroken() {
            return body.path("response_meta_data").path("session_break").asBoolean(false);
        }

        /** AerTicket's human-readable reason, wherever this endpoint puts it. */
        String info() {
            for (JsonNode n : new JsonNode[] {body.path("response_meta_data").path("info"), body.path("info"),
                    body.path("message"), body.path("error"), body.path("errors").path("description")}) {
                if (n.isString() && !n.asString().isBlank()) {
                    return n.asString();
                }
            }
            return "HTTP " + status;
        }
    }

    private record Token(String access, Instant expiresAt) {}

    private final AerTicketSettings settings;
    private final HttpClient http;
    private final JsonMapper json;
    private final Clock clock;
    private final Map<String, Token> tokens = new ConcurrentHashMap<>();

    AerTicketApi(AerTicketSettings settings, HttpClient http, JsonMapper json, Clock clock) {
        this.settings = settings;
        this.http = http;
        this.json = json;
        this.clock = clock;
    }

    ObjectNode object() {
        return json.createObjectNode();
    }

    Reply post(String path, JsonNode body, SupplierCall call) {
        return send("POST", path, body, call, true);
    }

    Reply get(String path, SupplierCall call) {
        return send("GET", path, null, call, true);
    }

    private Reply send(String method, String path, JsonNode body, SupplierCall call, boolean mayRefresh) {
        String refresh = refreshToken(call);
        Duration left = Duration.between(clock.instant(), call.deadline());
        if (left.isNegative() || left.isZero()) {
            throw failure(SupplierException.Kind.TIMEOUT, "No time left before the deadline for " + path, null);
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(settings.baseUrl() + path))
                .timeout(left.compareTo(MAX_CALL) < 0 ? left : MAX_CALL)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + accessToken(refresh, call))
                .header("X-Request-Id", call.traceId());
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8));
        } else {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> response = exchange(request.build(), path);
        int status = response.statusCode();
        if (status == 401 && mayRefresh) {
            tokens.remove(refresh);
            return send(method, path, body, call, false);
        }
        if (status == 401) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "AerTicket refused our access token", null);
        }
        if (status == 429) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "AerTicket rate limit reached on " + path, null);
        }
        if (status >= 500) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "HTTP " + status + " from AerTicket on " + path, null);
        }
        return new Reply(status, parse(response.body(), path));
    }

    private String accessToken(String refresh, SupplierCall call) {
        Token token = tokens.get(refresh);
        if (token != null && clock.instant().isBefore(token.expiresAt().minus(TOKEN_EARLY))) {
            return token.access();
        }
        ObjectNode body = object().put("refresh", refresh);
        Duration left = Duration.between(clock.instant(), call.deadline());
        HttpRequest request = HttpRequest.newBuilder(URI.create(settings.baseUrl() + "/auth/token/refresh"))
                .timeout(left.isNegative() || left.isZero() ? Duration.ofMillis(1) : (left.compareTo(MAX_CALL) < 0 ? left : MAX_CALL))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = exchange(request, "/auth/token/refresh");
        if (response.statusCode() >= 500) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "HTTP " + response.statusCode() + " from AerTicket on token refresh", null);
        }
        JsonNode reply = parse(response.body(), "/auth/token/refresh");
        String access = reply.path("access").asString("");
        if (response.statusCode() / 100 != 2 || access.isBlank()) {
            throw failure(SupplierException.Kind.UNAVAILABLE,
                    "AerTicket refused our refresh token: " + reply.path("error").asString("HTTP " + response.statusCode()), null);
        }
        Instant expiresAt = expiry(reply.path("expires_at"));
        tokens.put(refresh, new Token(access, expiresAt));
        return access;
    }

    /** {@code expires_at} is epoch seconds as a string, e.g. "1776494161.251821". */
    private Instant expiry(JsonNode value) {
        try {
            double seconds = value.isNumber() ? value.asDouble() : Double.parseDouble(value.asString());
            return Instant.ofEpochMilli((long) (seconds * 1000));
        } catch (RuntimeException e) {
            // Unknown expiry: use the token for a few minutes, then refresh.
            return clock.instant().plus(Duration.ofMinutes(5));
        }
    }

    private String refreshToken(SupplierCall call) {
        String own = call.credentials().get(AerTicketSettings.REFRESH_TOKEN);
        String token = own != null && !own.isBlank() ? own : settings.refreshToken();
        if (token == null || token.isBlank()) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "No AerTicket refresh token configured", null);
        }
        return token;
    }

    private HttpResponse<String> exchange(HttpRequest request, String path) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw failure(SupplierException.Kind.TIMEOUT, "AerTicket did not answer " + path + " in time", e);
        } catch (ConnectException e) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "Cannot connect to AerTicket", e);
        } catch (IOException e) {
            throw failure(SupplierException.Kind.UNAVAILABLE, "Network error talking to AerTicket on " + path, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failure(SupplierException.Kind.TIMEOUT, "Interrupted while calling AerTicket", e);
        }
    }

    private JsonNode parse(String body, String path) {
        if (body == null || body.isBlank()) {
            return json.createObjectNode();
        }
        try {
            return json.readTree(body);
        } catch (JacksonException e) {
            throw failure(SupplierException.Kind.INVALID_RESPONSE, "AerTicket sent something other than JSON on " + path, e);
        }
    }

    SupplierException failure(SupplierException.Kind kind, String message, Throwable cause) {
        return new SupplierException(settings.supplierId(), kind, message, cause);
    }
}
