package com.travelplatform.engagement.loyalty;

import com.travelplatform.loyalty.LoyaltyAdapter;
import com.travelplatform.loyalty.mock.DemoLoyaltyProgrammes;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Which loyalty adapter serves which bank. One adapter per bank: points never cross banks. */
@Component
public class LoyaltyAdapters {

    private final Map<String, LoyaltyAdapter> byTenant;

    public LoyaltyAdapters(@Value("${tp.loyalty.mock-tenants:}") List<String> mockTenants) {
        this.byTenant = mockTenants.stream()
                .map(String::strip)
                .filter(t -> !t.isEmpty())
                .collect(Collectors.toUnmodifiableMap(Function.identity(), DemoLoyaltyProgrammes::forTenant));
    }

    public Optional<LoyaltyAdapter> forTenant(String tenant) {
        return Optional.ofNullable(tenant).map(byTenant::get);
    }
}
