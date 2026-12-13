package com.travelplatform.transaction.payments;

import com.travelplatform.payments.PaymentGateway;
import com.travelplatform.payments.mock.MockPaymentGateway;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Which payment gateway serves which bank. Each bank gets its own instance and merchant account. */
@Component
public class PaymentGateways {

    private final Map<String, PaymentGateway> byTenant;

    public PaymentGateways(@Value("${tp.payments.mock-tenants:}") List<String> mockTenants) {
        this.byTenant = mockTenants.stream()
                .map(String::strip)
                .filter(t -> !t.isEmpty())
                .collect(Collectors.toUnmodifiableMap(Function.identity(), t -> new MockPaymentGateway()));
    }

    public Optional<PaymentGateway> forTenant(String tenant) {
        return Optional.ofNullable(tenant).map(byTenant::get);
    }
}
