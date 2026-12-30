package com.koinonia.groups.model.gateways;

import com.koinonia.groups.model.Wish;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Who wants a group near their home. Only who and when: where they live stays where they wrote it. */
public interface InterestRepository {
    Optional<Wish> find(UUID accountId);

    Set<UUID> findAll();

    /** Keeps the first date when it was already there. */
    void save(UUID accountId, Instant when);

    /** What the place has to be like, for someone who already waits. */
    void need(UUID accountId, boolean near, boolean stepFree);

    /** What each of these people needs, without those who do not wait. */
    Map<UUID, Wish> findAll(Collection<UUID> accountIds);

    /** Of these people, those who were not told about a group since {@code before}, who are told now. */
    Set<UUID> takeUntold(Collection<UUID> accountIds, Instant before, Instant now);

    void delete(Collection<UUID> accountIds);

    int deleteBefore(Instant when);
}
