package com.koinonia.groups.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * One person in one group. Only its leaders read it.
 *
 * @param message what the person told the leader when asking; {@code null} when nothing
 */
public record Membership(UUID groupId, UUID accountId, Status status, String message, Instant changedAt) {
    /** After a no, before asking again. */
    public static final Duration WAIT = Duration.ofDays(30);
    private static final int MESSAGE_MAX = 300;

    public static Membership ask(UUID groupId, UUID accountId, String message, Instant now) {
        final String clean = message == null || message.isBlank() ? null : message.strip();
        if (clean != null && clean.length() > MESSAGE_MAX) {
            throw GroupException.invalid("Mensaje: escribe hasta " + MESSAGE_MAX + " caracteres.");
        }
        return new Membership(groupId, accountId, Status.ASKED, clean, now);
    }

    /** What was written to ask is not needed any more. */
    public Membership answer(boolean accepted, Instant now) {
        if (status != Status.ASKED) {
            throw GroupException.changed();
        }
        return new Membership(groupId, accountId, accepted ? Status.IN : Status.DECLINED, null, now);
    }

    public boolean isIn() {
        return status == Status.IN;
    }

    public boolean blocksAsking(Instant now) {
        return status != Status.DECLINED || now.isBefore(changedAt.plus(WAIT));
    }

    public enum Status {
        ASKED,
        IN,
        DECLINED
    }
}
