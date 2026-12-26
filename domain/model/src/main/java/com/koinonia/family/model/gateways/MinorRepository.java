package com.koinonia.family.model.gateways;

import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MinorRepository {
    void add(Minor minor);

    /** @return {@code false} when it changed after the previous version */
    boolean update(Minor minor);

    /** It also takes the minor out of any home. */
    void delete(UUID id);

    Optional<Minor> findById(UUID id);

    List<Minor> findByRepresentative(UUID accountId);

    /** Those that wait first, oldest first. */
    List<Minor> findAll(int limit);

    void record(MinorEvent event);
}
