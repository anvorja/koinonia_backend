package com.koinonia.access;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public API of the access module for those who keep the records: who serves in what, never what it allows. */
public interface RoleHolders {
    /**
     * Names of the roles given to each account, without repeating. An account without any is not in the map, and
     * neither is the one of a super administrator when {@code viewer} may not know it.
     */
    Map<UUID, List<String>> rolesOf(String viewer, Collection<UUID> accountIds);

    Count count();

    /**
     * Counts accounts.
     *
     * @param with   accounts with at least one role
     * @param byRole every role, also those that nobody has. Someone with two roles is in both
     */
    record Count(int with, int without, Map<String, Integer> byRole) {
    }
}
