package com.travelplatform.connector.mock;

import com.travelplatform.connector.ConnectorDescriptor;
import com.travelplatform.connector.SupplierCall;
import com.travelplatform.connector.SupplierConnector;
import com.travelplatform.connector.SupplierException;
import com.travelplatform.model.FareBreakdown;
import com.travelplatform.model.FareOffer;
import com.travelplatform.model.FareType;
import com.travelplatform.model.FlightSearchRequest;
import com.travelplatform.model.Money;
import com.travelplatform.model.PassengerMix;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/** A supplier connector backed by {@link MockSchedule}, priced and behaving per its {@link MockSupplierProfile}. */
public final class MockSupplierConnector implements SupplierConnector {

    /** Special fares relative to the published fare, with the extra checked baggage they usually include. */
    private static final Map<FareType, BigDecimal> SPECIAL_FARE_FACTOR = Map.of(
            FareType.STUDENT, new BigDecimal("0.94"),
            FareType.SENIOR_CITIZEN, new BigDecimal("0.92"),
            FareType.ARMED_FORCES, new BigDecimal("0.90"),
            FareType.CORPORATE, new BigDecimal("0.95"));

    private static final Duration OFFER_VALIDITY = Duration.ofMinutes(20);

    private final MockSupplierProfile profile;
    private final ConnectorDescriptor descriptor;
    private final Clock clock;

    public MockSupplierConnector(MockSupplierProfile profile, Clock clock) {
        this.profile = profile;
        this.clock = clock;
        this.descriptor = new ConnectorDescriptor(profile.id(), profile.displayName(), "mock-1", profile.fareTypes());
    }

    public MockSupplierConnector(MockSupplierProfile profile) {
        this(profile, Clock.systemUTC());
    }

    @Override
    public ConnectorDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public List<FareOffer> searchFlights(FlightSearchRequest request, SupplierCall call) {
        simulateLatency(call);
        if (ThreadLocalRandom.current().nextDouble() < profile.failureRate()) {
            throw new SupplierException(profile.id(), SupplierException.Kind.UNAVAILABLE, "HTTP 503 from mock supplier");
        }
        return offers(request, BigDecimal.ONE);
    }

    @Override
    public Optional<FareOffer> reprice(String offerId, FlightSearchRequest originalRequest, SupplierCall call) {
        BigDecimal drift = BigDecimal.ONE.add(profile.repriceDrift());
        return offers(originalRequest, drift).stream().filter(o -> o.offerId().equals(offerId)).findFirst();
    }

    private List<FareOffer> offers(FlightSearchRequest request, BigDecimal drift) {
        Instant expiresAt = clock.instant().plus(OFFER_VALIDITY);
        List<FareOffer> offers = new ArrayList<>();
        for (MockSchedule.ScheduledFlight flight : MockSchedule.flights(request.origin(), request.destination(), request.departureDate())) {
            Random perFlight = new Random(flight.itinerary().journeyKey().hashCode() * 131L + profile.id().hashCode());
            if (perFlight.nextDouble() >= profile.coverage()) {
                continue;
            }
            double jitter = (perFlight.nextDouble() * 2 - 1) * profile.priceJitter().doubleValue();
            BigDecimal factor = profile.priceFactor().add(BigDecimal.valueOf(jitter)).multiply(drift);
            int seatsLeft = 1 + perFlight.nextInt(9);
            for (int family = 0; family < profile.fareFamilies().size(); family++) {
                String familyName = profile.fareFamilies().get(family);
                // Each step up a fare family: ~18% dearer, refundable, more baggage.
                BigDecimal familyFactor = BigDecimal.valueOf(1 + 0.18 * family);
                int baggage = 15 + 5 * family;
                offers.add(offer(request, flight, familyName, FareType.PUBLISHED, factor.multiply(familyFactor),
                        family > 0, baggage, seatsLeft, expiresAt));
                if (family == 0) {
                    for (FareType special : profile.fareTypes()) {
                        if (special != FareType.PUBLISHED) {
                            offers.add(offer(request, flight, familyName, special,
                                    factor.multiply(SPECIAL_FARE_FACTOR.getOrDefault(special, BigDecimal.ONE)),
                                    false, baggage + 10, seatsLeft, expiresAt));
                        }
                    }
                }
            }
        }
        offers.sort(Comparator.comparing(o -> o.price().netTotal()));
        return offers;
    }

    private FareOffer offer(FlightSearchRequest request, MockSchedule.ScheduledFlight flight, String family, FareType fareType,
                            BigDecimal factor, boolean refundable, int baggageKg, int seatsLeft, Instant expiresAt) {
        PassengerMix pax = request.passengers();
        BigDecimal adultFare = BigDecimal.valueOf(flight.marketFarePerAdult()).multiply(factor);
        BigDecimal base = adultFare.multiply(BigDecimal.valueOf(pax.adults()))
                .add(adultFare.multiply(new BigDecimal("0.75")).multiply(BigDecimal.valueOf(pax.children())))
                .add(adultFare.multiply(new BigDecimal("0.10")).multiply(BigDecimal.valueOf(pax.infants())));
        base = base.setScale(0, java.math.RoundingMode.HALF_UP);
        int seated = pax.adults() + pax.children();
        // Roughly 5% GST on base plus airport and fuel charges per seated traveller.
        BigDecimal taxes = base.multiply(new BigDecimal("0.05")).add(BigDecimal.valueOf(650L * seated));
        String offerId = profile.id() + ":" + Integer.toHexString(flight.itinerary().journeyKey().hashCode())
                + ":" + family.replace(' ', '-') + ":" + fareType;
        return new FareOffer(profile.id(), offerId, flight.itinerary(), request.cabin(), fareType, family,
                new FareBreakdown(new Money(base, Money.INR), new Money(taxes, Money.INR), Money.inr(profile.supplierFee())),
                refundable, baggageKg, seatsLeft, expiresAt);
    }

    private void simulateLatency(SupplierCall call) {
        long min = profile.minLatency().toMillis();
        long max = profile.maxLatency().toMillis();
        long sleep = min + (max > min ? ThreadLocalRandom.current().nextLong(max - min + 1) : 0);
        long untilDeadline = Duration.between(clock.instant(), call.deadline()).toMillis();
        try {
            if (sleep > untilDeadline) {
                Thread.sleep(Math.max(0, untilDeadline));
                throw new SupplierException(profile.id(), SupplierException.Kind.TIMEOUT, "No answer before the deadline");
            }
            Thread.sleep(sleep);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SupplierException(profile.id(), SupplierException.Kind.TIMEOUT, "Interrupted", e);
        }
    }
}
