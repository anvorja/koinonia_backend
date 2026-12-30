package com.koinonia.access.model;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Who may know which account is the one of the super administrator. For everyone else that account does not exist: the
 * one that can do everything is also the one worth attacking.
 *
 * @param roles  all who have one of them
 * @param people chosen one by one
 */
public record SuperAdminAudience(Set<Role> roles, Set<UUID> people) {
    /** Those who look at the accounts of others. Nobody else is ever told who has a role. */
    public static final Set<Role> ELIGIBLE = Set.copyOf(
            EnumSet.of(Role.PASTOR, Role.SECRETARY, Role.CHURCH_ADMIN, Role.TECHNICAL_ADMIN));
    private static final int MAX_PEOPLE = 50;

    public SuperAdminAudience {
        roles = Set.copyOf(roles);
        people = Set.copyOf(people);
        if (!ELIGIBLE.containsAll(roles) || people.size() > MAX_PEOPLE) {
            throw RoleChangeException.notAllowed();
        }
    }

    /** Super administrators know each other, and everyone knows themselves. */
    public boolean includes(AccountRoles viewer) {
        return viewer.superAdmin() || people.contains(viewer.account().id())
                || viewer.effective().stream().anyMatch(roles::contains);
    }
}
