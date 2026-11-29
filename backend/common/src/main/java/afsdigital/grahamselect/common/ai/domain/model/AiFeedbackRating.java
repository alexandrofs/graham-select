package afsdigital.grahamselect.common.ai.domain.model;

import java.util.Locale;
import java.util.Optional;

/**
 * User satisfaction rating (SM-5) for a Kerno AI diagnostic.
 */
public enum AiFeedbackRating {
    USEFUL,
    NOT_USEFUL;

    /**
     * Parses a raw rating strictly (case-insensitive, trimmed); returns empty for unknown values.
     */
    public static Optional<AiFeedbackRating> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (AiFeedbackRating rating : values()) {
            if (rating.name().equals(normalized)) {
                return Optional.of(rating);
            }
        }
        return Optional.empty();
    }
}
