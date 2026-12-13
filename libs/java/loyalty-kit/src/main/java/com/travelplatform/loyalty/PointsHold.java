package com.travelplatform.loyalty;

import java.util.Objects;

public record PointsHold(String holdId, String memberId, long points, Status status) {

    public enum Status { HELD, COMMITTED, RELEASED }

    public PointsHold {
        Objects.requireNonNull(holdId, "holdId");
        Objects.requireNonNull(memberId, "memberId");
        Objects.requireNonNull(status, "status");
        if (points <= 0) {
            throw new IllegalArgumentException("points must be positive");
        }
    }
}
