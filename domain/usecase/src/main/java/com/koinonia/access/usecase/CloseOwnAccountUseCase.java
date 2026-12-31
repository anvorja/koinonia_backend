package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.StatusChange;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Anyone may leave without asking. It stops at once and is erased later, like when an administrator closes it, so
 * there is time to regret it.
 */
public class CloseOwnAccountUseCase {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final SuperAdmins superAdmins;
    private final ResolveAccountUseCase resolveAccount;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public CloseOwnAccountUseCase(AccountRepository accounts, RoleAssignmentRepository roles, SuperAdmins superAdmins,
                                  ResolveAccountUseCase resolveAccount, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.superAdmins = superAdmins;
        this.resolveAccount = resolveAccount;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** @param word that they wrote to be sure */
    public void close(String subject, String word) {
        if (superAdmins.includes(subject)) {
            throw RoleChangeException.superAdminStays();
        }
        unitOfWork.run(() -> {
            roles.lockChanges();
            return change(StatusChange.ownClosure(resolveAccount.resolve(subject), word, clock.instant()));
        });
    }

    /** Only what they closed themselves: what the church closed, the church opens. */
    public void recover(String subject) {
        unitOfWork.run(() -> {
            roles.lockChanges();
            final Instant now = clock.instant();
            final Account account = accounts.findBySubject(subject).orElseThrow(RoleChangeException::notFound);
            return accounts.findStops(List.of(account.id())).stream()
                    .filter(stop -> stop.current() == AccountStatus.CLOSED && stop.own() && stop.until().isAfter(now))
                    .findFirst().map(stop -> change(StatusChange.reopening(account.id(), account.id(), now)))
                    .orElseThrow(RoleChangeException::statusUnchanged);
        });
    }

    private boolean change(StatusChange change) {
        if (!accounts.changeStatus(change)) {
            throw RoleChangeException.statusUnchanged();
        }
        return true;
    }
}
