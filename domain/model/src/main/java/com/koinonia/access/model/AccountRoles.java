package com.koinonia.access.model;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** An account with its current role assignments, and what they allow right now. */
public record AccountRoles(Account account, List<RoleAssignment> assignments) {

    public AccountRoles {
        assignments = List.copyOf(assignments);
    }

    /** Roles that count today: a suspended account has none, and neither does a person who is no longer verified. */
    public Set<Role> effective() {
        return assignments.stream().map(RoleAssignment::role).filter(this::canHold)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public Set<Role> grantable() {
        return effective().stream().map(Role::grants).flatMap(Collection::stream)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public boolean canHold(Role role) {
        return account.status() == AccountStatus.ACTIVE
                && (account.isVerified() || !role.needsVerifiedPerson());
    }

    /** Someone who may give no role has no business looking at the accounts of others. */
    public AccountRoles requireManager() {
        if (grantable().isEmpty()) {
            throw RoleChangeException.notAllowed();
        }
        return this;
    }

    /** Nobody changes their own roles, so an account cannot raise its privileges nor leave the church without one. */
    public void requireCanChange(Role role, Account target) {
        if (!grantable().contains(role)) {
            throw RoleChangeException.notAllowed();
        }
        if (account.id().equals(target.id())) {
            throw RoleChangeException.ownRoles();
        }
    }
}
