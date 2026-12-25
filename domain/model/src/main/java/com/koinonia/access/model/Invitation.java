package com.koinonia.access.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Invitation for one person, given by someone who knows who they are. Using it verifies the account.
 *
 * @param invitee who it is for, as written by the person who created it
 */
public record Invitation(UUID id, String invitee, UUID createdBy, Instant createdAt, Instant expiresAt, UUID usedBy,
                         Instant cancelledAt) {
    public static final int INVITEE_MAX = 120;
    public static final Duration VALIDITY = Duration.ofDays(7);

    public enum Status {
        PENDING,
        USED,
        EXPIRED,
        CANCELLED
    }

    public static Invitation create(String invitee, UUID createdBy, Instant now) {
        final String clean = invitee == null ? "" : invitee.strip().replaceAll("\\s+", " ");
        if (clean.isEmpty() || clean.length() > INVITEE_MAX) {
            throw InvitationException.invalidInvitee();
        }
        return new Invitation(UUID.randomUUID(), clean, createdBy, now, now.plus(VALIDITY), null, null);
    }

    public Status status(Instant now) {
        if (usedBy != null) {
            return Status.USED;
        }
        if (cancelledAt != null) {
            return Status.CANCELLED;
        }
        return now.isBefore(expiresAt) ? Status.PENDING : Status.EXPIRED;
    }
}
