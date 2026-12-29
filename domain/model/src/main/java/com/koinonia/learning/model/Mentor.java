package com.koinonia.learning.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * An adult who offers to go with others for a while. The office reads it before the community does.
 *
 * @param places how many people at the same time
 * @param minors also with people under 18, always through the adult who represents them
 * @param answer why the office did not publish it, or took it back
 */
public record Mentor(UUID accountId, Set<Area> areas, String about, int places, boolean minors, Review status,
                     String answer, Instant createdAt, int version) {
    private static final int ABOUT_MIN = 10;
    private static final int ABOUT_MAX = 600;
    private static final int PLACES_MAX = 5;

    public Mentor {
        areas = areas == null ? Set.of() : Set.copyOf(areas);
    }

    /** @param before version of the last offer of this person; 0 when there was none */
    public static Mentor offer(UUID accountId, Set<Area> areas, String about, int places, boolean minors, int before,
                               Instant now) {
        if (areas == null || areas.isEmpty()) {
            throw LearningException.invalid("Elige en qué puedes acompañar.");
        }
        if (places < 1 || places > PLACES_MAX) {
            throw LearningException.invalid("Escribe entre 1 y " + PLACES_MAX + " personas.");
        }
        return new Mentor(accountId, areas, Texts.required(about, ABOUT_MIN, ABOUT_MAX, "Qué ofreces"), places,
                minors, Review.WAITING, null, now, before + 1);
    }

    public Mentor publish(int seen) {
        if (seen != version || status != Review.WAITING) {
            throw LearningException.changed();
        }
        return next(Review.PUBLISHED, null);
    }

    /** Also after it was published. */
    public Mentor reject(String reason, int seen) {
        if (seen != version || status == Review.REJECTED) {
            throw LearningException.changed();
        }
        return next(Review.REJECTED, Workshop.reason(reason));
    }

    public boolean isPublished() {
        return status == Review.PUBLISHED;
    }

    private Mentor next(Review last, String why) {
        return new Mentor(accountId, areas, about, places, minors, last, why, createdAt, version + 1);
    }
}
