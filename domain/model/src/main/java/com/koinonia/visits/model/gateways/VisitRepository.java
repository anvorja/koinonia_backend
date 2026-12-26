package com.koinonia.visits.model.gateways;

import com.koinonia.visits.model.Visit;
import com.koinonia.visits.model.VisitEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VisitRepository {
    Optional<Visit> find(UUID id);

    /** The one that waits longest goes first. */
    List<Visit> findOpen();

    /** Any of them may be {@code null}. */
    Optional<Visit> findOpenOf(UUID accountId, UUID recordId);

    List<Visit> findOpenFor(UUID visitorId);

    /** @return {@code false} when that person already has one open */
    boolean add(Visit visit);

    /** @return {@code false} when someone changed it before */
    boolean update(Visit visit);

    void log(VisitEvent event);
}
