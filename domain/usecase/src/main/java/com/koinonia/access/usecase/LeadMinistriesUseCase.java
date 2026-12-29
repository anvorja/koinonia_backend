package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.MinistryLeaders;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.ScopeRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class LeadMinistriesUseCase implements MinistryLeaders {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final ScopeRepository scopes;
    private final FindScopesUseCase findScopes;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final SuperAdmins superAdmins;
    private final Clock clock;

    public LeadMinistriesUseCase(AccountRepository accounts, ScopeRepository scopes, FindScopesUseCase findScopes,
                                 ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                 SuperAdmins superAdmins, Clock clock) {
        this.accounts = accounts;
        this.scopes = scopes;
        this.findScopes = findScopes;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.superAdmins = superAdmins;
        this.clock = clock;
    }

    @Override
    public Map<UUID, Led> ministries() {
        return findScopes.withLeaders(scopes.findAll().stream().filter(scope -> scope.kind() == ScopeKind.MINISTRY)
                        .toList()).stream()
                .collect(Collectors.toMap(each -> each.scope().id(), each -> new Led(each.scope().name(),
                        each.leaders().stream().filter(Account::canUseCommunity)
                                .map(LeadMinistriesUseCase::identity).toList())));
    }

    @Override
    public Organizer organizer(String subject) {
        final AccountRoles caller = caller(subject).requireServiceOrganizer();
        final UUID id = caller.account().id();
        return new Organizer(id, ministries().entrySet().stream()
                .filter(each -> caller.clearsVolunteers() || caller.leads(each.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    @Override
    public Identity clearer(String subject) {
        return identity(caller(subject).requireVolunteerClearer().account());
    }

    @Override
    public List<UUID> clearers() {
        return Stream.concat(accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream(),
                        superAdmins.subjects().stream().flatMap(subject -> accounts.findBySubject(subject).stream()))
                .distinct().map(resolveRoles::of).filter(AccountRoles::clearsVolunteers)
                .map(person -> person.account().id()).toList();
    }

    private AccountRoles caller(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject));
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
