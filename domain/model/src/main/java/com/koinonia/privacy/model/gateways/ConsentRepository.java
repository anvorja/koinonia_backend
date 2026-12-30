package com.koinonia.privacy.model.gateways;

import com.koinonia.privacy.model.ConsentEvent;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public interface ConsentRepository {
    /** Until the transaction ends, nobody else decides or uses a decision of this person. */
    void lock(UUID accountId);

    /** Oldest first. */
    List<ConsentEvent> findAll(UUID accountId);

    /** The same for many people. Whoever decided nothing is not in the map. */
    default Map<UUID, List<ConsentEvent>> findAll(Collection<UUID> accountIds) {
        return accountIds.stream().distinct().collect(Collectors.toMap(Function.identity(), this::findAll));
    }

    void add(ConsentEvent event);
}
