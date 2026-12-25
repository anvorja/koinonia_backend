package com.koinonia.access.model;

import java.time.Instant;
import java.util.UUID;

/** @param invitationId invitation that proved the identity; {@code null} when someone authorized decided it */
public record VerificationChange(UUID accountId, VerificationStatus previous, VerificationStatus current,
                                 UUID changedBy, UUID invitationId, Instant changedAt) {
}
