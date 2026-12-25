package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.List;

/** Reads the roles from the database every time, so a removed role stops working with the next request. */
public class ResolveRolesUseCase {
    private final RoleAssignmentRepository roles;
    private final SuperAdmins superAdmins;
    private final Clock clock;

    public ResolveRolesUseCase(RoleAssignmentRepository roles, SuperAdmins superAdmins, Clock clock) {
        this.roles = roles;
        this.superAdmins = superAdmins;
        this.clock = clock;
    }

    public AccountRoles of(Account account) {
        return new AccountRoles(account, roles.findCurrent(List.of(account.id()), clock.instant()),
                superAdmins.includes(account.subject()));
    }
}
