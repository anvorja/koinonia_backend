package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Welcomers;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.List;
import java.util.stream.Stream;

public class GatherWelcomersUseCase implements Welcomers {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final SuperAdmins superAdmins;
    private final Clock clock;

    public GatherWelcomersUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                  ResolveRolesUseCase resolveRoles, SuperAdmins superAdmins, Clock clock) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.superAdmins = superAdmins;
        this.clock = clock;
    }

    @Override
    public Welcomer welcomer(String subject) {
        final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireWelcomer();
        return new Welcomer(identity(caller.account()), caller.coordinatesWelcome());
    }

    @Override
    public List<Identity> team() {
        return Stream.concat(accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream(),
                        superAdmins.subjects().stream().flatMap(subject -> accounts.findBySubject(subject).stream()))
                .distinct().map(resolveRoles::of).filter(AccountRoles::welcomesPeople)
                .map(person -> identity(person.account())).toList();
    }

    @Override
    public List<Identity> companions() {
        return accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream().map(resolveRoles::of)
                .filter(person -> !person.superAdmin() && person.welcomesPeople())
                .map(person -> identity(person.account())).toList();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
