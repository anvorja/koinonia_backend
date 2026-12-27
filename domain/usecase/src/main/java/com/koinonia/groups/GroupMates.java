package com.koinonia.groups;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Public API of the groups module: who shares a group with whom. One that is closed or paused has nobody. */
public interface GroupMates {
    /** Name of each group that this person leads, hosts or belongs to. */
    Map<UUID, String> groupsOf(UUID accountId);

    /** Who leads it, who hosts it and who belongs to it. */
    Set<UUID> peopleOf(UUID groupId);
}
