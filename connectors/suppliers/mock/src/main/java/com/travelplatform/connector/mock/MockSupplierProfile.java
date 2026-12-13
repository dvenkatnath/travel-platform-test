package com.travelplatform.connector.mock;

import com.travelplatform.model.FareType;
import com.travelplatform.model.SupplierId;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * How one mock supplier behaves.
 *
 * @param priceFactor    multiplier on the market base fare (0.97 = 3% cheaper than market)
 * @param priceJitter    random per-flight spread around that factor, stable per flight (0.06 = up to ±6%)
 * @param coverage       share of the day's flights this supplier sells, 0 to 1
 * @param supplierFee    flat fee per booking, in rupees
 * @param failureRate    chance a search fails as UNAVAILABLE, 0 to 1
 * @param repriceDrift   price change applied on re-price (0.02 = 2% dearer), to demo fare changes
 */
public record MockSupplierProfile(
        SupplierId id,
        String displayName,
        BigDecimal priceFactor,
        BigDecimal priceJitter,
        double coverage,
        long supplierFee,
        Set<FareType> fareTypes,
        List<String> fareFamilies,
        Duration minLatency,
        Duration maxLatency,
        double failureRate,
        BigDecimal repriceDrift) {

    public MockSupplierProfile {
        fareTypes = Set.copyOf(fareTypes);
        fareFamilies = List.copyOf(fareFamilies);
        if (fareFamilies.isEmpty()) throw new IllegalArgumentException("At least one fare family");
        if (coverage <= 0 || coverage > 1) throw new IllegalArgumentException("coverage must be in (0, 1]");
        if (failureRate < 0 || failureRate >= 1) throw new IllegalArgumentException("failureRate must be in [0, 1)");
        if (maxLatency.compareTo(minLatency) < 0) throw new IllegalArgumentException("maxLatency < minLatency");
    }

    /** Cheapest on most flights, published fares only, a bit slow. */
    public static MockSupplierProfile skyline() {
        return new MockSupplierProfile(new SupplierId("mock-skyline"), "Skyline Travel (mock)",
                new BigDecimal("0.97"), new BigDecimal("0.02"), 0.8, 99,
                Set.of(FareType.PUBLISHED), List.of("Saver", "Flexi"),
                Duration.ofMillis(400), Duration.ofMillis(900), 0.0, BigDecimal.ZERO);
    }

    /** Full schedule and special fares for students, seniors and armed forces. */
    public static MockSupplierProfile airhub() {
        return new MockSupplierProfile(new SupplierId("mock-airhub"), "AirHub (mock)",
                BigDecimal.ONE, new BigDecimal("0.01"), 1.0, 149,
                Set.of(FareType.PUBLISHED, FareType.STUDENT, FareType.SENIOR_CITIZEN, FareType.ARMED_FORCES),
                List.of("Saver", "Flexi", "Super Flexi"),
                Duration.ofMillis(200), Duration.ofMillis(500), 0.0, new BigDecimal("0.02"));
    }

    /** Fast, sometimes cheapest, corporate fares, and unreliable: fails 15% of searches. */
    public static MockSupplierProfile farebox() {
        return new MockSupplierProfile(new SupplierId("mock-farebox"), "FareBox (mock)",
                new BigDecimal("1.02"), new BigDecimal("0.07"), 0.9, 0,
                Set.of(FareType.PUBLISHED, FareType.CORPORATE), List.of("Value", "Flex"),
                Duration.ofMillis(100), Duration.ofMillis(300), 0.15, BigDecimal.ZERO);
    }

    public MockSupplierProfile withLatency(Duration min, Duration max) {
        return new MockSupplierProfile(id, displayName, priceFactor, priceJitter, coverage, supplierFee, fareTypes,
                fareFamilies, min, max, failureRate, repriceDrift);
    }

    public MockSupplierProfile withFailureRate(double rate) {
        return new MockSupplierProfile(id, displayName, priceFactor, priceJitter, coverage, supplierFee, fareTypes,
                fareFamilies, minLatency, maxLatency, rate, repriceDrift);
    }
}
