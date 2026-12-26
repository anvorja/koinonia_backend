package com.koinonia.safety.model.gateways;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** What keeps one person away from another, or from the whole community. */
public interface SafeguardRepository {
    /** Does nothing if it was already blocked. */
    void block(UUID blocker, UUID blocked, Instant at);

    void unblock(UUID blocker, UUID blocked);

    /** Newest first. */
    List<UUID> findBlocked(UUID blocker);

    /** In either direction. */
    boolean existsBlockBetween(UUID one, UUID other);

    /** @return {@code false} when the profile was already hidden */
    boolean hideProfile(UUID accountId, UUID reportId, Instant at);

    /** @return {@code false} when the profile was not hidden */
    boolean showProfile(UUID accountId);

    boolean isProfileHidden(UUID accountId);
}
