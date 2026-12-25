package com.koinonia.people.usecase;

import com.koinonia.people.model.Declaration;
import com.koinonia.people.model.gateways.DeclarationRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

final class InMemoryDeclarations implements DeclarationRepository {
    final Map<UUID, Declaration> stored = new HashMap<>();
    /** Someone else wins every race. */
    boolean busy;

    @Override
    public Optional<Declaration> find(UUID accountId) {
        return Optional.ofNullable(stored.get(accountId));
    }

    @Override
    public List<Declaration> findOpen(int limit) {
        return stored.values().stream().filter(each -> each.status() == Declaration.Status.OPEN).limit(limit).toList();
    }

    @Override
    public boolean save(Declaration declaration) {
        if (!busy) {
            stored.put(declaration.accountId(), declaration);
        }
        return !busy;
    }

    @Override
    public boolean reject(Declaration declaration, UUID answeredBy) {
        return save(declaration);
    }

    @Override
    public boolean accept(Declaration declaration) {
        return !busy && stored.remove(declaration.accountId()) != null;
    }

    @Override
    public void delete(UUID accountId) {
        stored.remove(accountId);
    }
}
