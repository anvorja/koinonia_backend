package com.koinonia.safety.model.gateways;

import com.koinonia.safety.model.Report;
import com.koinonia.safety.model.ReportEvent;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReportRepository {
    void add(Report report);

    Optional<Report> findById(UUID id);

    /** Newest first. */
    List<Report> findByReporter(UUID reporterId, int limit);

    /** Those that still need work, oldest first; or the closed ones, newest first. */
    List<Report> findByClosed(boolean closed, int limit);

    /** @return {@code false}, without changing anything, when someone else changed it before */
    boolean update(Report report);

    void record(ReportEvent event);

    /** Oldest first. */
    List<ReportEvent> findEvents(UUID reportId);

    void recordRead(UUID reportId, UUID readBy, Instant at);
}
