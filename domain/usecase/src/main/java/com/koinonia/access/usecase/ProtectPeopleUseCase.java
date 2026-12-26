package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.gateways.AccountRepository;
import java.util.Optional;
import java.util.UUID;

public class ProtectPeopleUseCase implements Protection {
    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final LimitAttemptsUseCase limitAttempts;

    public ProtectPeopleUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                ResolveRolesUseCase resolveRoles, LimitAttemptsUseCase limitAttempts) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.limitAttempts = limitAttempts;
    }

    @Override
    public Identity reporter(String subject) {
        final Account account = resolveAccount.resolve(subject);
        limitAttempts.register(account, LimitedAction.SAFETY_REPORT);
        return identity(account);
    }

    @Override
    public Protector protector(String subject) {
        final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireReportReviewer();
        // What they are counts even while a role waits for the second factor.
        return new Protector(identity(caller.account()), caller.held().contains(Role.PASTOR),
                caller.held().contains(Role.CARE_TEAM));
    }

    @Override
    public Optional<Identity> findByCode(String code) {
        final String clean = code == null ? "" : code.strip();
        return clean.length() == Account.CODE_LENGTH ? accounts.findByCode(clean).map(ProtectPeopleUseCase::identity)
                : Optional.empty();
    }

    @Override
    public boolean isSuspended(UUID accountId) {
        return accounts.findById(accountId).filter(account -> account.status() == AccountStatus.SUSPENDED).isPresent();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
