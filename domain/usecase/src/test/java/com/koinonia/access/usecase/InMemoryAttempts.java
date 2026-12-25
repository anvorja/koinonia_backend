package com.koinonia.access.usecase;

import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.gateways.AttemptRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

class InMemoryAttempts implements AttemptRepository {
    private final Map<String, Attempts> stored = new HashMap<>();

    @Override
    public Attempts add(UUID accountId, LimitedAction action, Duration period, Instant now) {
        return stored.merge(accountId + action.name(), new Attempts(1, now), (old, first) ->
                old.startedAt().plus(period).isAfter(now) ? new Attempts(old.count() + 1, old.startedAt()) : first);
    }
}
