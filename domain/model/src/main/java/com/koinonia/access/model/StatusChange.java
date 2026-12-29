package com.koinonia.access.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Suspension of an account or its end.
 *
 * @param reason    why it was suspended, only for those who may suspend; {@code null} when the account is reactivated
 * @param until     when a suspension ends by itself; {@code null} when someone has to end it
 * @param changedBy {@code null} when the time was over
 */
public record StatusChange(UUID accountId, AccountStatus previous, AccountStatus current, String reason,
                           Instant until, UUID changedBy, Instant changedAt) {
    public static final int REASON_MAX = 300;
    private static final Duration LONGEST = Duration.ofDays(366);

    public static StatusChange suspension(UUID accountId, String reason, Instant until, UUID changedBy,
                                          Instant when) {
        final String clean = reason == null ? "" : reason.strip();
        if (clean.isEmpty() || clean.length() > REASON_MAX) {
            throw RoleChangeException.invalidReason();
        }
        if (until != null && (!until.isAfter(when) || until.isAfter(when.plus(LONGEST)))) {
            throw RoleChangeException.invalidEnd();
        }
        return new StatusChange(accountId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, clean, until, changedBy,
                when);
    }

    public static StatusChange reactivation(UUID accountId, UUID changedBy, Instant when) {
        return new StatusChange(accountId, AccountStatus.SUSPENDED, AccountStatus.ACTIVE, null, null, changedBy, when);
    }

    /** The time of the suspension is over. */
    public static StatusChange lapse(UUID accountId, Instant when) {
        return reactivation(accountId, null, when);
    }
}
