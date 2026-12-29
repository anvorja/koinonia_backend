package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.NeedsOffice;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;
import java.time.Clock;
import java.util.List;
import java.util.function.Predicate;

public class GatherNeedsOfficeUseCase implements NeedsOffice {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final Clock clock;

    public GatherNeedsOfficeUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                    ResolveRolesUseCase resolveRoles, Clock clock) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.clock = clock;
    }

    @Override
    public Identity officer(String subject) {
        return identity(caller(subject).requireNeedsOfficer().account());
    }

    @Override
    public Identity pastor(String subject) {
        return identity(caller(subject).requirePastor().account());
    }

    @Override
    public boolean isOfficer(String subject) {
        return caller(subject).attendsNeeds();
    }

    @Override
    public boolean isPastor(String subject) {
        return caller(subject).isPastor();
    }

    @Override
    public List<Identity> officers() {
        return all(AccountRoles::attendsNeeds);
    }

    @Override
    public List<Identity> pastors() {
        return all(AccountRoles::isPastor);
    }

    private AccountRoles caller(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject));
    }

    private List<Identity> all(Predicate<AccountRoles> which) {
        return accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream().map(resolveRoles::of).filter(which)
                .map(person -> identity(person.account())).toList();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
