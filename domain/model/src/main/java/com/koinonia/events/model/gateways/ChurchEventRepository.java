package com.koinonia.events.model.gateways;

import com.koinonia.events.model.ChurchEvent;
import com.koinonia.events.model.EventAudience;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public interface ChurchEventRepository {
    /** Published events that have not ended at the given instant, soonest first. Drafts are never returned. */
    List<ChurchEvent> findPublishedNotEnded(Instant now, Set<EventAudience> audiences, int limit);
}
