package com.koinonia.access.usecase;

import com.koinonia.access.Carers;
import com.koinonia.access.Identity;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;
import java.time.Clock;
import java.util.List;

public class GatherCarersUseCase implements Carers {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final Clock clock;

    public GatherCarersUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                               ResolveRolesUseCase resolveRoles, Clock clock) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.clock = clock;
    }

    @Override
    public Identity carer(String subject) {
        return identity(resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireCarer().account());
    }

    @Override
    public List<Identity> team() {
        return accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream().map(resolveRoles::of)
                .filter(AccountRoles::caresAtHome).map(person -> identity(person.account())).toList();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
