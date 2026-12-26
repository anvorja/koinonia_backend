package com.koinonia.family.model.gateways;

import com.koinonia.family.model.Tie;
import com.koinonia.family.model.TieStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TieRepository {
    /** @return {@code false} when these two already have one open */
    boolean add(Tie tie);

    /** @return {@code false}, without changing anything, when it no longer had that status */
    boolean update(Tie tie, TieStatus expected);

    Optional<Tie> findById(UUID id);

    /** Waiting or confirmed, newest first. */
    List<Tie> findOpen(UUID person);

    /** All of them, in either direction. */
    List<Tie> findBetween(UUID one, UUID other);

    void deleteAll(UUID person);
}
