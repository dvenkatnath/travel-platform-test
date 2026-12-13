package com.travelplatform.loyalty;

public class LoyaltyException extends RuntimeException {

    public enum Kind {
        INSUFFICIENT_POINTS,
        UNKNOWN_MEMBER,
        /** The bank's LMS is down; the app hides the points option until it recovers. */
        UNAVAILABLE
    }

    private final Kind kind;

    public LoyaltyException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
