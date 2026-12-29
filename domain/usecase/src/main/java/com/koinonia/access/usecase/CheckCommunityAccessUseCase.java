package com.koinonia.access.usecase;

import com.koinonia.access.CommunityAccess;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.gateways.AccountRepository;
import java.util.function.Predicate;

public class CheckCommunityAccessUseCase implements CommunityAccess {
    private final AccountRepository accounts;
    private final ResolveRolesUseCase resolveRoles;

    public CheckCommunityAccessUseCase(AccountRepository accounts, ResolveRolesUseCase resolveRoles) {
        this.accounts = accounts;
        this.resolveRoles = resolveRoles;
    }

    @Override
    public boolean isGranted(String subject) {
        return is(subject, AccountRoles::canUseCommunity);
    }

    @Override
    public boolean canRead(String subject) {
        return is(subject, each -> each.canUseCommunity() || each.supervises());
    }

    private boolean is(String subject, Predicate<AccountRoles> allowed) {
        return subject != null && accounts.findBySubject(subject).map(resolveRoles::ofCaller).filter(allowed)
                .isPresent();
    }
}
