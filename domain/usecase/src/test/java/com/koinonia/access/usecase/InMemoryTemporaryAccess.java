package com.koinonia.access.usecase;

import com.koinonia.access.model.gateways.TemporaryAccessRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class InMemoryTemporaryAccess implements TemporaryAccessRepository {
    final Map<UUID, Instant> dates = new HashMap<>();

    @Override
    public void save(UUID accountId, Instant expiresAt) {
        dates.put(accountId, expiresAt);
    }

    @Override
    public List<UUID> findExpired(Instant now) {
        return dates.entrySet().stream().filter(entry -> !entry.getValue().isAfter(now)).map(Map.Entry::getKey)
                .toList();
    }

    @Override
    public boolean removeExpired(UUID accountId, Instant now) {
        return dates.containsKey(accountId) && !dates.get(accountId).isAfter(now)
                && dates.remove(accountId) != null;
    }
}
