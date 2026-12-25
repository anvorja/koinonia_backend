package com.koinonia.privacy.model.gateways;

import com.koinonia.privacy.model.ConsentEvent;
import java.util.List;
import java.util.UUID;

public interface ConsentRepository {
    /** Until the transaction ends, nobody else decides or uses a decision of this person. */
    void lock(UUID accountId);

    /** Oldest first. */
    List<ConsentEvent> findAll(UUID accountId);

    void add(ConsentEvent event);
}
