package com.koinonia.sharing.model.gateways;

import com.koinonia.sharing.model.Kit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What the church wants to give to each family. */
public interface KitRepository {
    /** By name. */
    List<Kit> findAll();

    Optional<Kit> find(UUID id);

    void add(Kit kit);

    /** @return {@code false} when someone changed it before */
    boolean update(Kit kit);

    void delete(UUID id);
}
