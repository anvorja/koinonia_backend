package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.Request;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RequestRepository {
    void add(Request request);

    Optional<Request> findForChange(UUID id);

    void update(Request request);

    /** The ones that wait first, from the oldest. */
    List<Request> findAll(int limit);

    List<Request> findByAccount(UUID accountId);

    int countWaiting(UUID accountId);

    /** Only while it waits. */
    boolean withdraw(UUID id, UUID accountId);

    void deleteByAccount(UUID accountId);

    int deleteAnsweredBefore(Instant moment);
}
