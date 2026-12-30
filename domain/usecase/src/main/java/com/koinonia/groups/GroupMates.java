package com.koinonia.groups;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Public API of the groups module: who shares a group with whom. One that is closed or paused has nobody. */
public interface GroupMates {
    /** Name of each group that this person leads, hosts or belongs to. */
    Map<UUID, String> groupsOf(UUID accountId);

    /** Who leads it, who hosts it and who belongs to it. */
    Set<UUID> peopleOf(UUID groupId);

    /** Of these people, those who are in some group that goes on. */
    default Set<UUID> inSome(Collection<UUID> accountIds) {
        return accountIds.stream().filter(each -> !groupsOf(each).isEmpty()).collect(Collectors.toSet());
    }
}
