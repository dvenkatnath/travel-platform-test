package com.travelplatform.model;

/** How many travellers of each type. Mirrors airline rules: 1 to 9 seated, one lap infant per adult. */
public record PassengerMix(int adults, int children, int infants) {

    public static final int MAX_SEATED = 9;

    public PassengerMix {
        if (adults < 1) throw new IllegalArgumentException("At least one adult is required");
        if (children < 0 || infants < 0) throw new IllegalArgumentException("Counts cannot be negative");
        if (adults + children > MAX_SEATED) throw new IllegalArgumentException("At most " + MAX_SEATED + " seated travellers");
        if (infants > adults) throw new IllegalArgumentException("Each infant needs an accompanying adult");
    }

    public static PassengerMix adults(int adults) {
        return new PassengerMix(adults, 0, 0);
    }

    public int total() {
        return adults + children + infants;
    }
}
