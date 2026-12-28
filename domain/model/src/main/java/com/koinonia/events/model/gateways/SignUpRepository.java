package com.koinonia.events.model.gateways;

import com.koinonia.events.model.SignUp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface SignUpRepository {
    /** Events where nobody signed up are missing. */
    Map<UUID, Integer> count(Collection<UUID> eventIds);

    List<SignUp> findByEvent(UUID eventId);

    List<UUID> findEvents(UUID accountId);

    void add(SignUp signUp);

    void remove(UUID eventId, UUID accountId);

    /** False when that person is not signed up. */
    boolean mark(UUID eventId, UUID accountId, Boolean came);

    void removeAll(UUID accountId);

    int removeEndedBefore(Instant when);
}
