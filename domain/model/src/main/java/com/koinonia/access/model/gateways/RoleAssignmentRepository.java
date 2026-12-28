package com.koinonia.access.model.gateways;

import com.koinonia.access.model.RoleAssignment;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RoleAssignmentRepository {
    /** Role changes run one at a time until the unit of work ends, so each one decides with up to date roles. */
    void lockChanges();

    /** Neither ended nor expired. */
    List<RoleAssignment> findCurrent(Collection<UUID> accountIds, Instant now);

    /** Those of everyone. */
    List<RoleAssignment> findAllCurrent(Instant now);

    /** Current assignments of these groups, ministries or sectors. */
    List<RoleAssignment> findCurrentIn(Collection<UUID> scopeIds, Instant now);

    /** Ends every current assignment of a scope. */
    void endAllIn(UUID scopeId, UUID endedBy, Instant when);

    /** Stores the assignment and closes an expired one of the same role, if there is any. */
    void save(RoleAssignment assignment);

    void end(UUID assignmentId, UUID endedBy, Instant when);
}
