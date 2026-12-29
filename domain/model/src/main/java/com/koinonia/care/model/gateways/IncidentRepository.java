package com.koinonia.care.model.gateways;

import com.koinonia.care.model.Incident;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository {
    void add(Incident incident);

    Optional<Incident> find(UUID id);

    /** Those that nobody attended go first, and then the newest. */
    List<Incident> findAll();

    /** Someone reported something about this person, and nobody attended it yet. */
    boolean isPendingAbout(UUID accountId);

    /** @return {@code false} when someone attended it before */
    boolean review(Incident incident);

    int deleteBefore(Instant when);
}
