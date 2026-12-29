package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Takes the access of an account away, or gives it back. The next request of that person already notices. */
public class SuspendAccountUseCase {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public SuspendAccountUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                                 ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                 UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** @param until when it ends by itself; {@code null} until someone ends it */
    public void suspend(String subject, UUID accountId, String reason, Instant until) {
        change(subject, accountId, (caller, now) -> StatusChange.suspension(accountId, reason, until, caller, now));
    }

    public void reactivate(String subject, UUID accountId) {
        change(subject, accountId, (caller, now) -> StatusChange.reactivation(accountId, caller, now));
    }

    /** @return how many accounts work again because their time was over */
    public int endLapsed() {
        return unitOfWork.run(() -> {
            roles.lockChanges();
            final Instant now = clock.instant();
            return (int) accounts.findLapsed(AccountStatus.SUSPENDED, now).stream()
                    .filter(each -> accounts.changeStatus(StatusChange.lapse(each, now))).count();
        });
    }

    /** What stopped each account. Reasons are only for those who may suspend; everyone else gets none. */
    public Map<UUID, StatusChange> stops(AccountRoles caller, Collection<UUID> accountIds) {
        return caller.suspendsPeople()
                ? accounts.findStops(accountIds).stream()
                        .collect(Collectors.toMap(StatusChange::accountId, Function.identity()))
                : Map.of();
    }

    private void change(String subject, UUID accountId, Decision decision) {
        unitOfWork.run(() -> {
            // A suspension stops the roles of the person, so both kinds of change wait for each other.
            roles.lockChanges();
            final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireSuspender();
            final Account target = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
            caller.requireCanSuspend(resolveRoles.of(target));
            if (!accounts.changeStatus(decision.by(caller.account().id(), clock.instant()))) {
                throw RoleChangeException.statusUnchanged();
            }
            return target;
        });
    }

    @FunctionalInterface
    private interface Decision {
        StatusChange by(UUID caller, Instant when);
    }
}
