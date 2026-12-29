package com.koinonia.family.model.gateways;

import com.koinonia.family.model.Tie;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TieRepository {
    /** @return {@code false} when these two already have one open */
    boolean add(Tie tie);

    /** @return {@code false}, without changing anything, when it is no longer as it was {@code before} */
    boolean update(Tie tie, Tie before);

    Optional<Tie> findById(UUID id);

    /** Waiting or confirmed, newest first. */
    List<Tie> findOpen(UUID person);

    /** All of them, in either direction. */
    List<Tie> findBetween(UUID one, UUID other);

    /** Those that counted and ended, the last one first. */
    List<Tie> findEnded(UUID person);

    void delete(UUID id);

    /** @return how many ties that ended, or that never counted, were deleted */
    int deleteOld(Instant endedBefore, Instant refusedBefore);

    void deleteAll(UUID person);
}
