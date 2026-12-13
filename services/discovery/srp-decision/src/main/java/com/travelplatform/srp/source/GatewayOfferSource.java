package com.travelplatform.srp.source;

import com.travelplatform.model.AirportCode;
import com.travelplatform.model.CabinClass;
import com.travelplatform.model.FareBreakdown;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.FlightSegment;
import com.travelplatform.model.Itinerary;
import com.travelplatform.model.Money;
import com.travelplatform.model.SupplierId;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Currency;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Calls the supplier gateway's search API and maps its JSON back into the canonical model. */
@Component
public class GatewayOfferSource implements OfferSource {

    record MoneyJson(String amount, String currency) {
        Money toMoney() {
            return new Money(new BigDecimal(amount), Currency.getInstance(currency));
        }
    }

    record SegmentJson(String carrierCode, String flightNumber, String origin, String destination,
                       OffsetDateTime departure, OffsetDateTime arrival) {}

    record PriceJson(MoneyJson baseFare, MoneyJson taxes, MoneyJson supplierFees) {}

    record OfferJson(String supplierId, String offerId, List<SegmentJson> segments, String cabin, String fareType,
                     String fareFamily, PriceJson price, boolean refundable, int checkedBaggageKg, int seatsLeft,
                     Instant expiresAt) {}

    record SearchJson(List<OfferJson> offers) {}

    private final GatewayProperties properties;
    private final JsonMapper json;
    private final HttpClient http;

    public GatewayOfferSource(GatewayProperties properties, JsonMapper json) {
        this.properties = properties;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    }

    @Override
    public List<FareOffer> search(String tenant, FlightSearchRequest request) {
        HttpResponse<String> response = post(tenant, "/api/v1/flights/search", searchBody(request));
        if (response.statusCode() != 200) {
            throw new OfferSourceException("Supplier gateway answered " + response.statusCode());
        }
        return json.readValue(response.body(), SearchJson.class).offers().stream().map(GatewayOfferSource::toOffer).toList();
    }

    @Override
    public Optional<FareOffer> reprice(String tenant, SupplierId supplier, String offerId, FlightSearchRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supplierId", supplier.value());
        body.put("offerId", offerId);
        body.put("search", searchBody(request));
        HttpResponse<String> response = post(tenant, "/api/v1/flights/reprice", body);
        if (response.statusCode() == 410 || response.statusCode() == 409) {
            return Optional.empty();
        }
        if (response.statusCode() != 200) {
            throw new OfferSourceException("Supplier gateway answered " + response.statusCode());
        }
        return Optional.of(toOffer(json.readValue(response.body(), OfferJson.class)));
    }

    private static Map<String, Object> searchBody(FlightSearchRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("origin", request.origin().value());
        body.put("destination", request.destination().value());
        body.put("departureDate", request.departureDate().toString());
        body.put("adults", request.passengers().adults());
        body.put("children", request.passengers().children());
        body.put("infants", request.passengers().infants());
        body.put("cabin", request.cabin().name());
        return body;
    }

    private HttpResponse<String> post(String tenant, String path, Object body) {
        HttpRequest httpRequest = HttpRequest.newBuilder(URI.create(properties.url() + path))
                .timeout(properties.timeout())
                .header("Content-Type", "application/json")
                .header("X-Tenant-Id", tenant)
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        try {
            return http.send(httpRequest, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new OfferSourceException("Supplier gateway unreachable: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OfferSourceException("Interrupted calling the supplier gateway");
        }
    }

    static FareOffer toOffer(OfferJson o) {
        List<FlightSegment> segments = o.segments().stream()
                .map(s -> new FlightSegment(s.carrierCode(), s.flightNumber(), AirportCode.of(s.origin()),
                        AirportCode.of(s.destination()), s.departure(), s.arrival()))
                .toList();
        return new FareOffer(new SupplierId(o.supplierId()), o.offerId(), new Itinerary(segments),
                CabinClass.valueOf(o.cabin()), FareType.valueOf(o.fareType()), o.fareFamily(),
                new FareBreakdown(o.price().baseFare().toMoney(), o.price().taxes().toMoney(), o.price().supplierFees().toMoney()),
                o.refundable(), o.checkedBaggageKg(), o.seatsLeft(), o.expiresAt());
    }

    public static class OfferSourceException extends RuntimeException {
        public OfferSourceException(String message) {
            super(message);
        }
    }
}
