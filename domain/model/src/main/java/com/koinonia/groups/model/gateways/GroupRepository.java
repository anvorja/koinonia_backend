package com.koinonia.groups.model.gateways;

import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupRepository {
    Optional<Group> find(UUID id);

    /** The same, and nobody else changes it or who belongs to it until the current transaction ends. */
    Optional<Group> findForChange(UUID id);

    List<Group> findAll(Collection<UUID> ids);

    List<Group> findOfficial();

    /** Oldest first. */
    List<Group> findProposed();

    /** Those that this person proposed or hosts. */
    List<Group> findByAccount(UUID accountId);

    void add(Group group);

    /** @return false, without changing anything, when someone else changed it first */
    boolean update(Group group);

    /** With everyone who belonged to it. */
    void delete(UUID id);

    int deleteRejectedBefore(Instant when);

    void log(GroupEvent event);
}
