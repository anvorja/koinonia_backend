package com.koinonia.access;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public API of the access module: who approves the groups of the church, and who leads each one. */
public interface GroupLeaders {
    /** The caller, only if they approve groups. Fails otherwise. */
    Identity approver(String subject);

    /** Everyone who approves them today, to tell them that one waits. */
    List<UUID> approvers();

    /**
     * Makes it official with its first leader, in the current transaction. Fails when another group has that name, or
     * when that person cannot lead.
     */
    void open(UUID groupId, String name, UUID leaderId, UUID approvedBy);

    /**
     * The only leader from now on, in the current transaction. Fails when the church closed the group, or when that
     * person cannot lead.
     */
    void replace(UUID groupId, UUID leaderId, UUID changedBy);

    /** Those of these groups that are still open, with who can lead them today. */
    Map<UUID, Led> find(Collection<UUID> groupIds);

    /** Open groups that this account leads today. */
    List<UUID> ledBy(UUID accountId);

    record Led(String name, List<Identity> leaders) {
        public boolean isLedBy(UUID accountId) {
            return leaders.stream().anyMatch(leader -> leader.id().equals(accountId));
        }
    }
}
