package com.travelplatform.transaction.booking.clients;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * JSON over HTTP to sibling services, always with the tenant header. Network failures throw
 * {@link ServiceUnavailableException}, which the saga retries; answers are returned as they are.
 */
@Component
public class ServiceHttp {

    public record Response(int status, JsonNode body) {
        public boolean ok() {
            return status >= 200 && status < 300;
        }
    }

    private final JsonMapper json;
    private final HttpClient http;
    private final Duration timeout;

    public ServiceHttp(JsonMapper json, ServicesProperties properties) {
        this.json = json;
        this.timeout = properties.timeout();
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public ObjectNode object() {
        return json.createObjectNode();
    }

    public JsonNode parse(String text) {
        return json.readTree(text);
    }

    public String write(Object value) {
        return json.writeValueAsString(value);
    }

    public Response post(String url, String tenant, Object body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url)).timeout(timeout)
                .header("X-Tenant-Id", tenant).header("Content-Type", "application/json")
                .POST(body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return send(request.build());
    }

    public Response get(String url, String tenant) {
        return send(HttpRequest.newBuilder(URI.create(url)).timeout(timeout).header("X-Tenant-Id", tenant).GET().build());
    }

    private Response send(HttpRequest request) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String body = response.body();
            JsonNode node = body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
            if (response.statusCode() >= 500) {
                throw new ServiceUnavailableException(request.uri().getPath() + " answered " + response.statusCode());
            }
            return new Response(response.statusCode(), node);
        } catch (IOException e) {
            throw new ServiceUnavailableException(request.uri().getPath() + " unreachable: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Interrupted");
        }
    }

    /** A sibling service is down or failed; worth retrying. */
    public static class ServiceUnavailableException extends RuntimeException {
        public ServiceUnavailableException(String message) {
            super(message);
        }
    }
}
