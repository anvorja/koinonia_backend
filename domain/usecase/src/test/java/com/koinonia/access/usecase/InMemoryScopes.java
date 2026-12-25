package com.koinonia.access.usecase;

import com.koinonia.access.model.Scope;
import com.koinonia.access.model.gateways.ScopeRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class InMemoryScopes implements ScopeRepository {
    private final Map<UUID, Scope> open = new LinkedHashMap<>();

    @Override
    public List<Scope> findAll() {
        return List.copyOf(open.values());
    }

    @Override
    public List<Scope> findAll(Collection<UUID> ids) {
        return open.values().stream().filter(scope -> ids.contains(scope.id())).toList();
    }

    @Override
    public void save(Scope scope, UUID createdBy, Instant when) {
        open.put(scope.id(), scope);
    }

    @Override
    public void rename(UUID id, String name) {
        open.computeIfPresent(id, (key, old) -> new Scope(id, old.kind(), name));
    }

    @Override
    public void close(UUID id, UUID closedBy, Instant when) {
        open.remove(id);
    }
}
