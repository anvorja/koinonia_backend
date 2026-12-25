package com.koinonia.people.model.gateways;

import com.koinonia.people.model.ImportJob;
import com.koinonia.people.model.ImportRow;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ImportRepository {
    void add(ImportJob job, List<ImportRow> rows);

    Optional<ImportJob> find(UUID id);

    /** Only one import is confirmed at a time, until the unit of work ends. */
    Optional<ImportJob> lock(UUID id);

    /** Only while it is pending. */
    List<ImportRow> rows(UUID id);

    /** Only after it was confirmed. */
    List<ImportJob.RowResult> results(UUID id);

    /** Erases what the file brought and keeps what happened with each row. */
    void finish(ImportJob job, UUID finishedBy, List<ImportJob.RowResult> results);

    /** Erases what the files that nobody confirmed brought. */
    void expire(Instant createdBefore, Instant now);

    /** Newest first. */
    List<ImportJob> findLatest(int limit);
}
