package com.koinonia.access.model.gateways;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Until when each temporary password works. The password itself is not kept anywhere. */
public interface TemporaryAccessRepository {
    /** Replaces the previous date. Whoever is ending the same access waits, and then finds the new one. */
    void save(UUID accountId, Instant expiresAt);

    List<UUID> findExpired(Instant now);

    /** @return {@code false} when it was renewed or ended in the meantime */
    boolean removeExpired(UUID accountId, Instant now);
}
