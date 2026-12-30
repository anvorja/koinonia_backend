package com.koinonia.access.usecase;

import com.koinonia.access.AuthenticatorWatcher;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AuthenticatorRemoval;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.AuthenticatorRemovals;
import com.koinonia.access.model.gateways.CredentialProvider;
import com.koinonia.access.model.gateways.WebSessions;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * For who lost their phone. An email is not enough: an administrator sees in person who they are. Nobody does it for
 * themselves nor for the super administrator, whose app is only removed at the identity provider.
 */
public class RemoveAuthenticatorUseCase {
    private final AccountRepository accounts;
    private final AuthenticatorRemovals removals;
    private final CredentialProvider credentials;
    private final WebSessions browsers;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final List<AuthenticatorWatcher> watchers;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public RemoveAuthenticatorUseCase(AccountRepository accounts, AuthenticatorRemovals removals,
                                      CredentialProvider credentials, WebSessions browsers,
                                      ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                      List<AuthenticatorWatcher> watchers, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.removals = removals;
        this.credentials = credentials;
        this.browsers = browsers;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.watchers = watchers;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public void remove(String subject, UUID accountId, String code) {
        unitOfWork.run(() -> {
            final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireCloser();
            final Account target = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
            caller.requireCanSuspend(resolveRoles.of(target));
            removals.save(AuthenticatorRemoval.of(target, code, caller.account().id(), clock.instant()));
            watchers.forEach(watcher -> watcher.authenticatorRemoved(accountId));
            browsers.closeAll(target.subject());
            // The last one: without it, nothing of the above stays written.
            if (!credentials.removeAuthenticator(target.subject())) {
                throw RoleChangeException.noAuthenticator();
            }
            return target;
        });
    }
}
