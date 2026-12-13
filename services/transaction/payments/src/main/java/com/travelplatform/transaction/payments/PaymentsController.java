package com.travelplatform.transaction.payments;

import com.travelplatform.model.Money;
import com.travelplatform.payments.AuthorizeRequest;
import com.travelplatform.payments.Authorization;
import com.travelplatform.payments.PaymentGateway;
import com.travelplatform.payments.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authorise, capture and void, for the booking saga only. */
@RestController
@RequestMapping("/api/v1/payments")
class PaymentsController {

    record MethodBody(@NotNull PaymentMethod.Type type, @NotBlank String token) {}

    record AuthorizeBody(@NotNull BigDecimal amount, @NotNull @Valid MethodBody method, @NotBlank String idempotencyKey,
                         @NotBlank String reference) {}

    record PaymentView(String id, String status, String amount, String currency, String methodLabel, String declineReason) {
        static PaymentView of(Authorization a) {
            return new PaymentView(a.id(), a.status().name(), a.amount().amount().toPlainString(),
                    a.amount().currency().getCurrencyCode(), a.methodLabel(), a.declineReason());
        }
    }

    private final PaymentGateways gateways;

    PaymentsController(PaymentGateways gateways) {
        this.gateways = gateways;
    }

    @PostMapping("/authorize")
    PaymentView authorize(@RequestHeader("X-Tenant-Id") String tenant, @Valid @RequestBody AuthorizeBody body) {
        return PaymentView.of(gateway(tenant).authorize(new AuthorizeRequest(new Money(body.amount(), Money.INR),
                new PaymentMethod(body.method().type(), body.method().token()), body.idempotencyKey(), body.reference())));
    }

    @PostMapping("/{id}/capture")
    PaymentView capture(@RequestHeader("X-Tenant-Id") String tenant, @PathVariable String id) {
        return PaymentView.of(gateway(tenant).capture(id));
    }

    @PostMapping("/{id}/void")
    PaymentView voidAuthorization(@RequestHeader("X-Tenant-Id") String tenant, @PathVariable String id) {
        return PaymentView.of(gateway(tenant).voidAuthorization(id));
    }

    private PaymentGateway gateway(String tenant) {
        return gateways.forTenant(tenant).orElseThrow(UnknownTenantException::new);
    }

    static final class UnknownTenantException extends RuntimeException {
        UnknownTenantException() {
            super("Tenant cannot be served");
        }
    }
}
