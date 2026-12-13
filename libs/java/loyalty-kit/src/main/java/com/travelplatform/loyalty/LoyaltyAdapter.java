package com.travelplatform.loyalty;

/**
 * One bank's loyalty system. Points are spent in two steps so a failed booking never costs the
 * customer points: {@link #hold} reserves them, then {@link #commit} spends or {@link #release}
 * returns them. Every method must be idempotent; the saga retries with the same ids.
 */
public interface LoyaltyAdapter {

    LoyaltyProgramme programme();

    /** Points the member can spend now, net of open holds. */
    long availablePoints(String memberId);

    /**
     * Reserves points. The same idempotency key returns the same hold.
     *
     * @throws LoyaltyException INSUFFICIENT_POINTS, UNKNOWN_MEMBER or UNAVAILABLE
     */
    PointsHold hold(String memberId, long points, String idempotencyKey);

    /** Spends a held amount. Committing a committed hold is not an error. */
    void commit(String holdId);

    /** Returns held points. Releasing a released or unknown hold is not an error. */
    void release(String holdId);
}
