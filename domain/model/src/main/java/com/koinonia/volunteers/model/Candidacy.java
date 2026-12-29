package com.koinonia.volunteers.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * One person who offered to serve. Only that person and those who organize the service read it.
 *
 * @param message what they told them; {@code null} when nothing, and once it was answered
 */
public record Candidacy(UUID opportunityId, UUID accountId, Status status, String message, Instant changedAt) {
    /** After a no, before asking again. */
    public static final Duration WAIT = Duration.ofDays(30);
    private static final int MESSAGE_MAX = 300;

    public static Candidacy offer(UUID opportunityId, UUID accountId, String message, Instant now) {
        return new Candidacy(opportunityId, accountId, Status.ASKED, Texts.optional(message, MESSAGE_MAX, "Mensaje"),
                now);
    }

    public Candidacy answer(boolean accepted, Instant now) {
        if (status != Status.ASKED) {
            throw VolunteerException.changed();
        }
        return new Candidacy(opportunityId, accountId, accepted ? Status.ASSIGNED : Status.DECLINED, null, now);
    }

    public Candidacy dismiss(Instant now) {
        if (!isAssigned()) {
            throw VolunteerException.changed();
        }
        return new Candidacy(opportunityId, accountId, Status.DECLINED, null, now);
    }

    public boolean isAssigned() {
        return status == Status.ASSIGNED;
    }

    public boolean blocksAsking(Instant now) {
        return status != Status.DECLINED || now.isBefore(changedAt.plus(WAIT));
    }

    public enum Status {
        ASKED,
        ASSIGNED,
        DECLINED
    }
}
