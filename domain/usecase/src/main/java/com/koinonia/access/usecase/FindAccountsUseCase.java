package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lets those who give roles see who has one, or find the person who will receive it. */
public class FindAccountsUseCase {
    static final int SEARCH_LIMIT = 20;
    private static final int STAFF_LIMIT = 200;
    private static final int SEARCH_MIN = 2;

    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final SuperAdmins superAdmins;
    private final HideSuperAdminsUseCase hideSuperAdmins;
    private final LimitAttemptsUseCase limitAttempts;
    private final Clock clock;

    public FindAccountsUseCase(AccountRepository accounts, RoleAssignmentRepository roles, SuperAdmins superAdmins,
                               HideSuperAdminsUseCase hideSuperAdmins, LimitAttemptsUseCase limitAttempts,
                               Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.superAdmins = superAdmins;
        this.hideSuperAdmins = hideSuperAdmins;
        this.limitAttempts = limitAttempts;
        this.clock = clock;
    }

    /** @param text part of a name or a whole account code; empty to get everyone who has a role */
    public List<AccountRoles> find(AccountRoles caller, String text) {
        caller.requireManager();
        final Instant now = clock.instant();
        final String clean = text == null ? "" : text.strip();
        if (clean.isEmpty()) {
            return withRoles(caller, accounts.findWithRoles(now, STAFF_LIMIT), now);
        }
        if (clean.length() < SEARCH_MIN) {
            throw RoleChangeException.shortSearch();
        }
        limitAttempts.register(caller.account(), LimitedAction.PEOPLE_SEARCH);
        return withRoles(caller, accounts.search(clean, SEARCH_LIMIT), now);
    }

    /** To who may not know them, a super administrator is nobody: no other answer would keep the secret. */
    private List<AccountRoles> withRoles(AccountRoles caller, List<Account> all, Instant now) {
        final boolean told = hideSuperAdmins.mayKnow(caller);
        final List<Account> found = all.stream().filter(each -> told || !superAdmins.includes(each.subject()))
                .toList();
        final Map<UUID, List<RoleAssignment>> byAccount = roles
                .findCurrent(found.stream().map(Account::id).toList(), now)
                .stream().collect(Collectors.groupingBy(RoleAssignment::accountId));
        return found.stream()
                .map(account -> new AccountRoles(account, byAccount.getOrDefault(account.id(), List.of()),
                        superAdmins.includes(account.subject()), true)).toList();
    }
}
