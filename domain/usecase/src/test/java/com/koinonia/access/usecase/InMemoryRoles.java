package com.koinonia.access.usecase;

import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

class InMemoryRoles implements RoleAssignmentRepository {
    final List<RoleAssignment> stored = new ArrayList<>();
    boolean locked;

    @Override
    public void lockChanges() {
        locked = true;
    }

    @Override
    public List<RoleAssignment> findCurrent(Collection<UUID> accountIds, Instant now) {
        return stored.stream().filter(role -> accountIds.contains(role.accountId()) && role.isCurrent(now)).toList();
    }

    @Override
    public List<RoleAssignment> findAllCurrent(Instant now) {
        return stored.stream().filter(role -> role.isCurrent(now)).toList();
    }

    @Override
    public List<RoleAssignment> findCurrentIn(Collection<UUID> scopeIds, Instant now) {
        return stored.stream().filter(role -> role.scopeId() != null && scopeIds.contains(role.scopeId()))
                .filter(role -> role.isCurrent(now)).toList();
    }

    @Override
    public void endAllIn(UUID scopeId, UUID endedBy, Instant when) {
        stored.removeIf(role -> scopeId.equals(role.scopeId()));
    }

    @Override
    public void save(RoleAssignment assignment) {
        stored.add(assignment);
    }

    @Override
    public void end(UUID assignmentId, UUID endedBy, Instant when) {
        stored.removeIf(role -> role.id().equals(assignmentId));
    }
}
