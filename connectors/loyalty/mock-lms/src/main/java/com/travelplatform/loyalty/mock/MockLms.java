package com.travelplatform.loyalty.mock;

import com.travelplatform.loyalty.LoyaltyAdapter;
import com.travelplatform.loyalty.LoyaltyException;
import com.travelplatform.loyalty.LoyaltyProgramme;
import com.travelplatform.loyalty.PointsHold;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory loyalty system for one demo bank. Balances start from the seed and reset on
 * restart, which suits demos. Thread-safe: all changes to one member happen under its lock.
 */
public final class MockLms implements LoyaltyAdapter {

    private final LoyaltyProgramme programme;
    private final Map<String, Long> balances = new ConcurrentHashMap<>();
    private final Map<String, PointsHold> holds = new ConcurrentHashMap<>();
    private final Map<String, String> holdByKey = new ConcurrentHashMap<>();

    public MockLms(LoyaltyProgramme programme, Map<String, Long> seedBalances) {
        this.programme = programme;
        this.balances.putAll(seedBalances);
    }

    @Override
    public LoyaltyProgramme programme() {
        return programme;
    }

    @Override
    public long availablePoints(String memberId) {
        Long balance = balances.get(memberId);
        if (balance == null) {
            throw new LoyaltyException(LoyaltyException.Kind.UNKNOWN_MEMBER, "Unknown member");
        }
        return balance - held(memberId);
    }

    @Override
    public synchronized PointsHold hold(String memberId, long points, String idempotencyKey) {
        String existing = holdByKey.get(idempotencyKey);
        if (existing != null) {
            return holds.get(existing);
        }
        if (points < programme.minRedeem()) {
            throw new IllegalArgumentException("Spend at least " + programme.minRedeem() + " " + programme.pointsName());
        }
        if (availablePoints(memberId) < points) {
            throw new LoyaltyException(LoyaltyException.Kind.INSUFFICIENT_POINTS, "Not enough " + programme.pointsName());
        }
        PointsHold hold = new PointsHold("hold-" + UUID.randomUUID(), memberId, points, PointsHold.Status.HELD);
        holds.put(hold.holdId(), hold);
        holdByKey.put(idempotencyKey, hold.holdId());
        return hold;
    }

    @Override
    public synchronized void commit(String holdId) {
        PointsHold hold = holds.get(holdId);
        if (hold == null) {
            throw new IllegalArgumentException("Unknown hold");
        }
        if (hold.status() == PointsHold.Status.HELD) {
            balances.merge(hold.memberId(), -hold.points(), Long::sum);
            holds.put(holdId, new PointsHold(holdId, hold.memberId(), hold.points(), PointsHold.Status.COMMITTED));
        } else if (hold.status() == PointsHold.Status.RELEASED) {
            throw new IllegalStateException("Hold was released");
        }
    }

    @Override
    public synchronized void release(String holdId) {
        PointsHold hold = holds.get(holdId);
        if (hold != null && hold.status() == PointsHold.Status.HELD) {
            holds.put(holdId, new PointsHold(holdId, hold.memberId(), hold.points(), PointsHold.Status.RELEASED));
        }
    }

    /** For tests and the demo console. */
    public PointsHold find(String holdId) {
        return holds.get(holdId);
    }

    private long held(String memberId) {
        return holds.values().stream()
                .filter(h -> h.memberId().equals(memberId) && h.status() == PointsHold.Status.HELD)
                .mapToLong(PointsHold::points)
                .sum();
    }
}
