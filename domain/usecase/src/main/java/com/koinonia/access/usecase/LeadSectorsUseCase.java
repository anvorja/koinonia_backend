package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Sectors;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.gateways.ScopeRepository;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class LeadSectorsUseCase implements Sectors {
    private final ScopeRepository scopes;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;

    public LeadSectorsUseCase(ScopeRepository scopes, ResolveAccountUseCase resolveAccount,
                              ResolveRolesUseCase resolveRoles) {
        this.scopes = scopes;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
    }

    @Override
    public Viewer viewer(String subject) {
        final AccountRoles caller = caller(subject).requireCoverageViewer();
        return new Viewer(caller.account().id(), caller.seesWholeCity(), all().entrySet().stream()
                .filter(each -> caller.leads(each.getKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    @Override
    public Identity organizer(String subject) {
        final Account account = caller(subject).requireCityViewer().account();
        return new Identity(account.id(), account.displayName(), account.code());
    }

    @Override
    public void checkDistributionViewer(String subject) {
        caller(subject).requireDistributionViewer();
    }

    @Override
    public Map<UUID, String> all() {
        return scopes.findAll().stream().filter(each -> each.kind() == ScopeKind.SECTOR)
                .collect(Collectors.toMap(Scope::id, Scope::name));
    }

    private AccountRoles caller(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject));
    }
}
