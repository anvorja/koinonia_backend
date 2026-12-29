package com.koinonia.care.model.gateways;

import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.Outing;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareRepository {
    Optional<CareCase> find(UUID id);

    /** The same, and nobody else changes it until the current transaction ends. */
    Optional<CareCase> findForChange(UUID id);

    /** The one that is not closed. */
    Optional<CareCase> findOpenOf(UUID accountId);

    /** Also the closed ones. */
    List<CareCase> findAllOf(UUID accountId);

    /** The one that waits longest goes first. */
    List<CareCase> findOpen();

    /** @return {@code false} when that person already has one open */
    boolean add(CareCase care);

    /** @return {@code false} when someone changed it before */
    boolean update(CareCase care);

    /** With its visits. */
    void delete(UUID id);

    int deleteClosedBefore(Instant when);

    Optional<Outing> findVisit(UUID id);

    /** The newest first. */
    List<Outing> findVisits(UUID caseId);

    /** Those that have not ended, of every case. */
    List<Outing> findOpenVisits();

    void addVisit(Outing visit);

    /** @return {@code false} when someone changed it before */
    boolean updateVisit(Outing visit);

    void log(CareEvent event);
}
