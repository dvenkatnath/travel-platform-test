package com.travelplatform.model;

import java.util.Locale;
import java.util.Optional;

/** Gender as airlines record it on a ticket. */
public enum Gender {
    MALE, FEMALE;

    /**
     * The gender a title implies, for titles that imply one. "Dr" and "Capt" do not, so the
     * customer app asks for gender separately when one of those is chosen.
     */
    public static Optional<Gender> fromTitle(String title) {
        if (title == null) {
            return Optional.empty();
        }
        return switch (title.strip().toLowerCase(Locale.ROOT).replace(".", "")) {
            case "mr", "mstr", "master" -> Optional.of(MALE);
            case "ms", "mrs", "miss" -> Optional.of(FEMALE);
            default -> Optional.empty();
        };
    }
}
