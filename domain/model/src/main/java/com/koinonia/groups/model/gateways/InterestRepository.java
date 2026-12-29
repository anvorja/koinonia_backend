package com.koinonia.groups.model.gateways;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Who wants a group near their home. Only who and when: where they live stays where they wrote it. */
public interface InterestRepository {
    Optional<Instant> find(UUID accountId);

    Set<UUID> findAll();

    /** Keeps the first date when it was already there. */
    void save(UUID accountId, Instant when);

    void delete(Collection<UUID> accountIds);

    int deleteBefore(Instant when);
}
