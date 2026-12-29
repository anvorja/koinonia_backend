package com.koinonia.learning.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone teaches others for free. The office reads it before the community does.
 *
 * @param answer why it was rejected or cancelled; {@code null} otherwise
 */
public record Workshop(UUID id, UUID hostId, WorkshopDetails details, Review status, String answer, Instant createdAt,
                       int version) {
    public static final int MAX_PER_PERSON = 5;
    private static final int REASON_MIN = 5;
    private static final int REASON_MAX = 300;

    public static Workshop propose(UUID host, WorkshopDetails details, Instant now) {
        return new Workshop(UUID.randomUUID(), host, details.validate(now), Review.WAITING, null, now, 1);
    }

    /** What people already read does not change: it is cancelled and proposed again. */
    public Workshop edit(WorkshopDetails changed, int seen, Instant now) {
        requireSeen(seen);
        if (status != Review.WAITING && status != Review.REJECTED) {
            throw LearningException.changed();
        }
        return next(changed.validate(now), Review.WAITING, null);
    }

    public Workshop publish(int seen, Instant now) {
        requireSeen(seen);
        if (status != Review.WAITING) {
            throw LearningException.changed();
        }
        return next(details.validate(now), Review.PUBLISHED, null);
    }

    public Workshop reject(String reason, int seen) {
        requireSeen(seen);
        if (status != Review.WAITING) {
            throw LearningException.changed();
        }
        return next(details, Review.REJECTED, reason(reason));
    }

    public Workshop cancel(String reason, int seen, Instant now) {
        requireSeen(seen);
        if (status != Review.WAITING && status != Review.PUBLISHED || hasEnded(now)) {
            throw LearningException.changed();
        }
        return next(details, Review.CANCELLED, reason(reason));
    }

    static String reason(String text) {
        return Texts.required(text, REASON_MIN, REASON_MAX, "Motivo");
    }

    public boolean isOpen(Instant now) {
        return status == Review.PUBLISHED && startsAt().isAfter(now);
    }

    public Instant startsAt() {
        return details.startsAt().atZone(WorkshopDetails.CHURCH).toInstant();
    }

    public boolean hasEnded(Instant now) {
        return !details.endsAt().atZone(WorkshopDetails.CHURCH).toInstant().isAfter(now);
    }

    private void requireSeen(int seen) {
        if (seen != version) {
            throw LearningException.changed();
        }
    }

    private Workshop next(WorkshopDetails with, Review last, String why) {
        return new Workshop(id, hostId, with, last, why, createdAt, version + 1);
    }
}
