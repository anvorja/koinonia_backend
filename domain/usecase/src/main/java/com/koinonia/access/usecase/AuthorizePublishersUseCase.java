package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Publishers;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;

public class AuthorizePublishersUseCase implements Publishers {
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;

    public AuthorizePublishersUseCase(ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles) {
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
    }

    @Override
    public Identity agendaEditor(String subject) {
        return identity(caller(subject).requireAgendaEditor());
    }

    @Override
    public Identity churchEditor(String subject) {
        return identity(caller(subject).requireChurchEditor());
    }

    @Override
    public Identity welcomeWriter(String subject) {
        return identity(caller(subject).requireWelcomeWriter());
    }

    @Override
    public Identity welcomeApprover(String subject) {
        return identity(caller(subject).requireWelcomeApprover());
    }

    private AccountRoles caller(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject));
    }

    private static Identity identity(AccountRoles caller) {
        final Account account = caller.account();
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
