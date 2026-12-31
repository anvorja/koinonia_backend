package com.koinonia.access.usecase;

import com.koinonia.access.Community;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Visitors;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public class IdentifyPeopleUseCase implements People, Visitors, Community {
    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final SuperAdmins superAdmins;

    public IdentifyPeopleUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                 ResolveRolesUseCase resolveRoles, SuperAdmins superAdmins) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.superAdmins = superAdmins;
    }

    @Override
    public Identity caller(String subject) {
        return identity(resolveAccount.resolve(subject));
    }

    /** Those who confirm who a person is also keep the record of that person. */
    @Override
    public Identity recordKeeper(String subject) {
        return identity(resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireVerifier().account());
    }

    @Override
    public List<Identity> findAll(Collection<UUID> accountIds) {
        return accounts.findAll(accountIds).stream().map(IdentifyPeopleUseCase::identity).toList();
    }

    @Override
    public boolean isInCommunity(UUID accountId) {
        return accounts.findById(accountId).map(resolveRoles::of).filter(AccountRoles::canUseCommunity).isPresent();
    }

    /** Who runs the platform, only with their second factor. */
    @Override
    public boolean mayLook(String subject) {
        final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject));
        return caller.canUseCommunity() || caller.supervises();
    }

    @Override
    public Set<UUID> inCommunity(Collection<UUID> accountIds) {
        return accounts.findAll(accountIds).stream().filter(Account::canUseCommunity)
                .filter(each -> !superAdmins.includes(each.subject())).map(Account::id).collect(Collectors.toSet());
    }

    @Override
    public List<UUID> everyone() {
        final Set<UUID> technical = superAdmins.subjects().stream()
                .flatMap(subject -> accounts.findBySubject(subject).stream()).map(Account::id)
                .collect(Collectors.toSet());
        return accounts.findCommunity().stream().filter(id -> !technical.contains(id)).toList();
    }

    @Override
    public boolean mayVisit(UUID accountId) {
        return accounts.findById(accountId).map(resolveRoles::of).filter(AccountRoles::visitsPeople).isPresent();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
