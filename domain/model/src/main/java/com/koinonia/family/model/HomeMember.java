package com.koinonia.family.model;

import java.time.Instant;
import java.util.UUID;

/**
 * An adult with an account, or a minor brought by the person who represents them.
 *
 * @param accountId {@code null} for a minor
 * @param minorId   {@code null} for an adult
 * @param invitedBy who invited the adult or brought the minor
 * @param active    {@code false} while the adult has not accepted
 */
public record HomeMember(UUID id, UUID homeId, UUID accountId, UUID minorId, UUID invitedBy, boolean active,
                         Instant since) {
    public static HomeMember founder(UUID homeId, UUID accountId, Instant now) {
        return new HomeMember(UUID.randomUUID(), homeId, accountId, null, accountId, true, now);
    }

    public static HomeMember invited(UUID homeId, UUID accountId, UUID by, Instant now) {
        return new HomeMember(UUID.randomUUID(), homeId, accountId, null, by, false, now);
    }

    public static HomeMember minor(UUID homeId, UUID minorId, UUID by, Instant now) {
        return new HomeMember(UUID.randomUUID(), homeId, null, minorId, by, true, now);
    }
}
