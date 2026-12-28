package com.koinonia.events.model.gateways;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import com.koinonia.events.model.EventStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ChurchEventRepository {
    /** Events that have not ended at the given instant, soonest first. */
    List<ChurchEvent> findNotEnded(Instant now, Set<EventAudience> audiences, Set<EventStatus> statuses, int limit);

    /** For who prepares the agenda: what has not ended, every draft, and what still keeps its list of people. */
    List<ChurchEvent> findManaged(Instant now, int limit);

    Optional<ChurchEvent> findById(UUID id);

    /** Nobody else changes it nor signs up until the current transaction ends. */
    Optional<ChurchEvent> findForChange(UUID id);

    /** Stores the event as it is now, and what it said in its history. False when someone changed it before. */
    boolean save(ChurchEvent event, UUID changedBy, Instant when);

    boolean deleteDraft(UUID id, int version);
}
