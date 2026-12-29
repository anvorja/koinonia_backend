package com.koinonia.access.usecase;

import com.koinonia.access.AccountDataHolder;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.CredentialProvider;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Closes an account at once, and erases it when the time to undo that is over. */
public class CloseAccountUseCase {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final CredentialProvider credentials;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final List<AccountDataHolder> holders;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public CloseAccountUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                               CredentialProvider credentials, ResolveAccountUseCase resolveAccount,
                               ResolveRolesUseCase resolveRoles, List<AccountDataHolder> holders,
                               UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.credentials = credentials;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.holders = holders;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** @param code of the person, written again by the caller to be sure of who it is */
    public void close(String subject, UUID accountId, String reason, String code) {
        change(subject, accountId, (target, caller) ->
                StatusChange.closure(target, reason, code, caller, clock.instant()));
    }

    public void reopen(String subject, UUID accountId) {
        change(subject, accountId, (target, caller) ->
                StatusChange.reopening(target.id(), caller, clock.instant()));
    }

    /** One that fails does not stop the others, and the next time tries it again. */
    public int eraseDue() {
        int erased = 0;
        DomainException failure = null;
        for (final UUID accountId : accounts.findLapsed(AccountStatus.CLOSED, clock.instant())) {
            try {
                erased += unitOfWork.run(() -> erase(accountId)) ? 1 : 0;
            } catch (DomainException failed) {
                failure = failed;
            }
        }
        if (failure != null) {
            throw failure;
        }
        return erased;
    }

    private boolean erase(UUID accountId) {
        roles.lockChanges();
        final Instant now = clock.instant();
        // Someone may have undone it, or another server may have erased it.
        if (!accounts.findLapsed(AccountStatus.CLOSED, now).contains(accountId)) {
            return false;
        }
        final String subject = accounts.findById(accountId).orElseThrow().subject();
        holders.forEach(holder -> holder.eraseAccount(accountId));
        roles.findCurrent(List.of(accountId), now).forEach(role -> roles.end(role.id(), null, now));
        accounts.erase(accountId);
        // The last one: if the provider fails, everything stays as it was.
        credentials.delete(subject);
        return true;
    }

    private void change(String subject, UUID accountId, Decision decision) {
        unitOfWork.run(() -> {
            roles.lockChanges();
            final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireCloser();
            final Account target = accounts.findById(accountId).filter(each -> !isDue(each))
                    .orElseThrow(RoleChangeException::notFound);
            caller.requireCanSuspend(resolveRoles.of(target));
            if (!accounts.changeStatus(decision.by(target, caller.account().id()))) {
                throw RoleChangeException.statusUnchanged();
            }
            return target;
        });
    }

    /** Without a date to erase it, because it already was, or with one that arrived. */
    private boolean isDue(Account account) {
        return account.status() == AccountStatus.CLOSED && accounts.findStops(List.of(account.id())).stream()
                .noneMatch(stop -> stop.until().isAfter(clock.instant()));
    }

    @FunctionalInterface
    private interface Decision {
        StatusChange by(Account target, UUID caller);
    }
}
