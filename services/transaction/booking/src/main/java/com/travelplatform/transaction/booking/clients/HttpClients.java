package com.travelplatform.transaction.booking.clients;

import com.travelplatform.transaction.booking.clients.Clients.HoldOutcome;
import com.travelplatform.transaction.booking.clients.Clients.PaymentOutcome;
import com.travelplatform.transaction.booking.clients.Clients.Quote;
import com.travelplatform.transaction.booking.clients.Clients.QuoteOutcome;
import com.travelplatform.transaction.booking.clients.Clients.TicketOutcome;
import java.math.BigDecimal;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** HTTP implementations of {@link Clients} against the platform services' APIs. */
@Configuration(proxyBeanMethods = false)
public class HttpClients {

    @Bean
    Clients.Pricing pricing(ServiceHttp http, ServicesProperties services) {
        return (tenant, offerRef, searchJson, segment, fareTypes) -> {
            ObjectNode body = http.object();
            body.put("offerRef", offerRef);
            body.set("search", http.parse(searchJson));
            ObjectNode customer = body.putObject("customer");
            customer.put("segment", segment);
            fareTypes.forEach(customer.putArray("eligibleFareTypes")::add);
            ServiceHttp.Response r = http.post(services.srp() + "/api/v1/flights/quote", tenant, body);
            if (r.status() == 410) {
                return QuoteOutcome.of(QuoteOutcome.Kind.GONE);
            }
            if (r.status() == 403) {
                return QuoteOutcome.of(QuoteOutcome.Kind.NOT_ELIGIBLE);
            }
            requireOk(r, "quote");
            JsonNode q = r.body();
            return QuoteOutcome.ok(new Quote(q.path("supplierId").asString(), q.path("offerId").asString(),
                    http.write(q.path("segments")), q.path("fareFamily").asString(), q.path("fareType").asString(),
                    q.path("promotion").isNull() ? null : q.path("promotion").asString(null),
                    money(q, "sell"), money(q, "net"), money(q, "margin")));
        };
    }

    @Bean
    Clients.Supplier supplier(ServiceHttp http, ServicesProperties services) {
        return new Clients.Supplier() {
            @Override
            public TicketOutcome book(String tenant, String supplierId, String offerId, String searchJson,
                                      String travellersJson, String contactJson, String key) {
                ObjectNode body = http.object();
                body.put("supplierId", supplierId);
                body.put("offerId", offerId);
                body.set("search", http.parse(searchJson));
                body.set("travellers", http.parse(travellersJson));
                body.set("contact", http.parse(contactJson));
                body.put("idempotencyKey", key);
                ServiceHttp.Response r = http.post(services.supplierGateway() + "/api/v1/flights/book", tenant, body);
                if (r.status() == 409) {
                    return TicketOutcome.rejected("Supplier no longer available for this bank");
                }
                requireOk(r, "book");
                return ticketOutcome(r.body());
            }

            @Override
            public TicketOutcome status(String tenant, String supplierId, String supplierRef) {
                ObjectNode body = http.object();
                body.put("supplierId", supplierId);
                body.put("supplierRef", supplierRef);
                ServiceHttp.Response r = http.post(services.supplierGateway() + "/api/v1/flights/booking-status", tenant, body);
                requireOk(r, "check booking");
                return ticketOutcome(r.body());
            }

            @Override
            public void cancel(String tenant, String supplierId, String supplierRef) {
                ObjectNode body = http.object();
                body.put("supplierId", supplierId);
                body.put("supplierRef", supplierRef);
                requireOk(http.post(services.supplierGateway() + "/api/v1/flights/cancel", tenant, body), "cancel");
            }
        };
    }

    @Bean
    Clients.Loyalty loyalty(ServiceHttp http, ServicesProperties services) {
        return new Clients.Loyalty() {
            @Override
            public HoldOutcome hold(String tenant, String memberId, long points, String key) {
                ObjectNode body = http.object();
                body.put("memberId", memberId);
                body.put("points", points);
                body.put("idempotencyKey", key);
                ServiceHttp.Response r = http.post(services.loyalty() + "/api/v1/points/holds", tenant, body);
                if (r.status() == 409 || r.status() == 404 || r.status() == 400) {
                    return new HoldOutcome(false, null, null, r.body().path("detail").asString("Points could not be held"));
                }
                requireOk(r, "hold points");
                return new HoldOutcome(true, r.body().path("holdId").asString(), new BigDecimal(r.body().path("value").asString()), null);
            }

            @Override
            public void commit(String tenant, String holdId) {
                requireOk(http.post(services.loyalty() + "/api/v1/points/holds/" + holdId + "/commit", tenant, null), "commit points");
            }

            @Override
            public void release(String tenant, String holdId) {
                requireOk(http.post(services.loyalty() + "/api/v1/points/holds/" + holdId + "/release", tenant, null), "release points");
            }
        };
    }

    @Bean
    Clients.Payments payments(ServiceHttp http, ServicesProperties services) {
        return new Clients.Payments() {
            @Override
            public PaymentOutcome authorize(String tenant, BigDecimal amount, String methodType, String token, String key,
                                            String reference) {
                ObjectNode body = http.object();
                body.put("amount", amount);
                ObjectNode method = body.putObject("method");
                method.put("type", methodType);
                method.put("token", token);
                body.put("idempotencyKey", key);
                body.put("reference", reference);
                ServiceHttp.Response r = http.post(services.payments() + "/api/v1/payments/authorize", tenant, body);
                if (r.status() == 400) {
                    return new PaymentOutcome(false, null, null, r.body().path("detail").asString("Payment method not accepted"));
                }
                requireOk(r, "authorise payment");
                JsonNode p = r.body();
                return "AUTHORIZED".equals(p.path("status").asString())
                        ? new PaymentOutcome(true, p.path("id").asString(), p.path("methodLabel").asString(), null)
                        : new PaymentOutcome(false, p.path("id").asString(), p.path("methodLabel").asString(), p.path("declineReason").asString());
            }

            @Override
            public void capture(String tenant, String paymentId) {
                requireOk(http.post(services.payments() + "/api/v1/payments/" + paymentId + "/capture", tenant, null), "capture");
            }

            @Override
            public void voidPayment(String tenant, String paymentId) {
                requireOk(http.post(services.payments() + "/api/v1/payments/" + paymentId + "/void", tenant, null), "void");
            }
        };
    }

    private static BigDecimal money(JsonNode node, String field) {
        return new BigDecimal(node.path(field).path("amount").asString());
    }

    private static void requireOk(ServiceHttp.Response r, String what) {
        if (!r.ok()) {
            throw new IllegalStateException(what + " answered " + r.status() + ": " + r.body().path("detail").asString(""));
        }
    }

    private static TicketOutcome ticketOutcome(JsonNode b) {
        return switch (b.path("status").asString("")) {
            case "CONFIRMED" -> TicketOutcome.confirmed(b.path("pnr").asString(), b.path("supplierRef").asString());
            case "PENDING" -> TicketOutcome.pending(b.path("supplierRef").asString(), b.path("reason").asString("Airline still ticketing"));
            default -> TicketOutcome.rejected(b.path("reason").asString("Rejected"));
        };
    }
}
