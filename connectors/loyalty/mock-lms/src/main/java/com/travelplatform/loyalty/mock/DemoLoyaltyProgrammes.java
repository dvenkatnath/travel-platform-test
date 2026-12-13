package com.travelplatform.loyalty.mock;

import com.travelplatform.loyalty.LoyaltyProgramme;
import java.math.BigDecimal;
import java.util.Map;

/**
 * The fictional demo banks' programmes and the balances of their demo customers. Member ids
 * match the personas the customer BFF's mock bank sign-in issues.
 */
public final class DemoLoyaltyProgrammes {

    public static MockLms forTenant(String tenant) {
        return switch (tenant) {
            case "aurora" -> new MockLms(new LoyaltyProgramme("Aurora Points", new BigDecimal("0.50"), 500),
                    Map.of("aur-1001", 42_500L, "aur-1002", 3_200L));
            case "meridian" -> new MockLms(new LoyaltyProgramme("Meridian Miles", new BigDecimal("0.40"), 500),
                    Map.of("mer-2001", 18_200L, "mer-2002", 96_000L));
            case "saffron" -> new MockLms(new LoyaltyProgramme("Saffron Coins", BigDecimal.ONE, 100),
                    Map.of("saf-3001", 9_600L, "saf-3002", 5_400L));
            default -> throw new IllegalArgumentException("No demo loyalty programme for " + tenant);
        };
    }

    private DemoLoyaltyProgrammes() {}
}
