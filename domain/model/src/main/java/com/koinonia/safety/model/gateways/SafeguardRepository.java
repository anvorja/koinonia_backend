package com.koinonia.safety.model.gateways;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** What keeps one person away from another, or from the whole community. */
public interface SafeguardRepository {
    /** Does nothing if it was already blocked. */
    void block(UUID blocker, UUID blocked, Instant at);

    void unblock(UUID blocker, UUID blocked);

    /** Those of a deleted account, in both directions. */
    void forget(UUID accountId);

    /** Newest first. */
    List<UUID> findBlocked(UUID blocker);

    /** In either direction. */
    boolean existsBlockBetween(UUID one, UUID other);

    /** @return {@code false} when the profile was already hidden */
    boolean hideProfile(UUID accountId, UUID reportId, Instant at);

    /** @return {@code false} when the profile was not hidden */
    boolean showProfile(UUID accountId);

    boolean isProfileHidden(UUID accountId);

    /** Of these people, those who blocked {@code one} or were blocked by them. */
    default Set<UUID> findApart(UUID one, Collection<UUID> others) {
        return others.stream().filter(each -> existsBlockBetween(one, each)).collect(Collectors.toSet());
    }

    default Set<UUID> findHidden(Collection<UUID> accountIds) {
        return accountIds.stream().filter(this::isProfileHidden).collect(Collectors.toSet());
    }
}
