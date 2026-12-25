package com.koinonia.access.model;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An account with its current role assignments, and what they allow right now.
 *
 * @param superAdmin whether the server configuration names this account as super administrator
 */
public record AccountRoles(Account account, List<RoleAssignment> assignments, boolean superAdmin) {

    public AccountRoles {
        assignments = List.copyOf(assignments);
    }

    /** Roles that count today: a suspended account has none, and neither does a person who is no longer verified. */
    public Set<Role> effective() {
        final Stream<Role> configured = superAdmin ? Stream.of(Role.SUPER_ADMIN) : Stream.empty();
        return Stream.concat(configured, assignments.stream().map(RoleAssignment::role)).filter(this::canHold)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public boolean canUseCommunity() {
        return account.canUseCommunity() || effective().contains(Role.SUPER_ADMIN);
    }

    public Set<Role> grantable() {
        return effective().stream().map(Role::grants).flatMap(Collection::stream)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public boolean canHold(Role role) {
        return account.status() == AccountStatus.ACTIVE
                && (account.isVerified() || !role.needsVerifiedPerson());
    }

    public boolean verifiesPeople() {
        return effective().stream().anyMatch(Role::verifiesPeople);
    }

    public AccountRoles requireVerifier() {
        if (!verifiesPeople()) {
            throw RoleChangeException.notAllowed();
        }
        return this;
    }

    /**
     * Without verification the roles of a person stop working, so changing it needs the same authority as changing
     * every role they have. Otherwise a secretary could leave the church without a pastor.
     */
    public void requireCanVerify(AccountRoles target) {
        requireVerifier();
        if (account.id().equals(target.account().id())) {
            throw RoleChangeException.ownVerification();
        }
        if (target.superAdmin()
                || !grantable().containsAll(target.assignments().stream().map(RoleAssignment::role).toList())) {
            throw RoleChangeException.notAllowed();
        }
    }

    /** Someone who may give no role has no business looking at the accounts of others. */
    public AccountRoles requireManager() {
        if (grantable().isEmpty()) {
            throw RoleChangeException.notAllowed();
        }
        return this;
    }

    /** Nobody changes their own roles, and nobody at all changes those of a super administrator. */
    public void requireCanChange(Role role, AccountRoles target) {
        if (!grantable().contains(role)) {
            throw RoleChangeException.notAllowed();
        }
        if (account.id().equals(target.account().id())) {
            throw RoleChangeException.ownRoles();
        }
        if (target.superAdmin()) {
            throw RoleChangeException.notAllowed();
        }
    }
}
