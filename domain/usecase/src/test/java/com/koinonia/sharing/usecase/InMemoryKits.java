package com.koinonia.sharing.usecase;

import com.koinonia.sharing.model.Kit;
import com.koinonia.sharing.model.gateways.KitRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

class InMemoryKits implements KitRepository {
    private final Map<UUID, Kit> all = new LinkedHashMap<>();

    @Override
    public List<Kit> findAll() {
        return List.copyOf(all.values());
    }

    @Override
    public Optional<Kit> find(UUID id) {
        return Optional.ofNullable(all.get(id));
    }

    @Override
    public void add(Kit kit) {
        all.put(kit.id(), kit);
    }

    @Override
    public boolean update(Kit kit) {
        return all.get(kit.id()).version() == kit.version() - 1 && all.put(kit.id(), kit) != null;
    }

    @Override
    public void delete(UUID id) {
        all.remove(id);
    }
}
