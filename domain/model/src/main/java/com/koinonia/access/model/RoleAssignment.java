package com.koinonia.access.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A role given to an account.
 *
 * @param scopeId   group, ministry or territory where it applies; {@code null} for the whole church
 * @param grantedBy account that gave it; {@code null} when it was created with the installation
 * @param expiresAt moment when it stops working; {@code null} when it has no end date
 */
public record RoleAssignment(UUID id, UUID accountId, Role role, UUID scopeId, UUID grantedBy, Instant grantedAt,
                             Instant expiresAt) {

    public RoleAssignment {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(grantedAt, "grantedAt");
        if (role.isScoped() == (scopeId == null)) {
            throw new IllegalArgumentException("The scope does not match the role " + role);
        }
    }

    public boolean isCurrent(Instant now) {
        return expiresAt == null || now.isBefore(expiresAt);
    }
}
