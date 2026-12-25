package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.SignIn;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.List;

/** Reads the roles from the database every time, so a removed role stops working with the next request. */
public class ResolveRolesUseCase {
    private final RoleAssignmentRepository roles;
    private final SuperAdmins superAdmins;
    private final SignIn signIn;
    private final Clock clock;

    public ResolveRolesUseCase(RoleAssignmentRepository roles, SuperAdmins superAdmins, SignIn signIn,
                               Clock clock) {
        this.roles = roles;
        this.superAdmins = superAdmins;
        this.signIn = signIn;
        this.clock = clock;
    }

    /** For the person making the request: what they can do also depends on how they signed in. */
    public AccountRoles ofCaller(Account account) {
        return resolve(account, signIn.hasSecondFactor());
    }

    /** For anyone else. */
    public AccountRoles of(Account account) {
        return resolve(account, true);
    }

    private AccountRoles resolve(Account account, boolean secondFactor) {
        return new AccountRoles(account, roles.findCurrent(List.of(account.id()), clock.instant()),
                superAdmins.includes(account.subject()), secondFactor);
    }
}
