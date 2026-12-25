package com.koinonia.access.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Suspension of an account or its end.
 *
 * @param reason why it was suspended, only for those who may suspend; {@code null} when the account is reactivated
 */
public record StatusChange(UUID accountId, AccountStatus previous, AccountStatus current, String reason,
                           UUID changedBy, Instant changedAt) {
    public static final int REASON_MAX = 300;

    public static StatusChange suspension(UUID accountId, String reason, UUID changedBy, Instant when) {
        final String clean = reason == null ? "" : reason.strip();
        if (clean.isEmpty() || clean.length() > REASON_MAX) {
            throw RoleChangeException.invalidReason();
        }
        return new StatusChange(accountId, AccountStatus.ACTIVE, AccountStatus.SUSPENDED, clean, changedBy, when);
    }

    public static StatusChange reactivation(UUID accountId, UUID changedBy, Instant when) {
        return new StatusChange(accountId, AccountStatus.SUSPENDED, AccountStatus.ACTIVE, null, changedBy, when);
    }
}
