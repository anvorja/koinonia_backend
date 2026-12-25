package com.koinonia.access.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;

public class CheckCommunityAccessUseCase implements CommunityAccess {
    private final AccountRepository accounts;
    private final ResolveRolesUseCase resolveRoles;

    public CheckCommunityAccessUseCase(AccountRepository accounts, ResolveRolesUseCase resolveRoles) {
        this.accounts = accounts;
        this.resolveRoles = resolveRoles;
    }

    @Override
    public boolean isGranted(String subject) {
        return subject != null && accounts.findBySubject(subject).map(resolveRoles::ofCaller)
                .filter(AccountRoles::canUseCommunity).isPresent();
    }
}
