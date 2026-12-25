package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Gives and removes roles. Who may do it is checked again inside the lock, never with what the client says. */
public class ChangeRolesUseCase {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ChangeRolesUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                              ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                              UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** @param expiresAt moment when the role stops working, or {@code null} */
    public RoleAssignment grant(String subject, UUID accountId, Role role, Instant expiresAt) {
        return unitOfWork.run(() -> {
            final AccountRoles caller = lockAndResolve(subject);
            final AccountRoles target = target(accountId);
            caller.requireCanChange(role, target.account());
            final Instant now = clock.instant();
            requireGrantable(target, role, expiresAt, now);
            final RoleAssignment assignment = new RoleAssignment(UUID.randomUUID(), accountId, role, null,
                    caller.account().id(), now, expiresAt);
            roles.save(assignment);
            return assignment;
        });
    }

    public void revoke(String subject, UUID accountId, UUID assignmentId) {
        unitOfWork.run(() -> {
            final AccountRoles caller = lockAndResolve(subject);
            final AccountRoles target = target(accountId);
            final RoleAssignment assignment = target.assignments().stream()
                    .filter(candidate -> candidate.id().equals(assignmentId)).findFirst()
                    .orElseThrow(RoleChangeException::notFound);
            caller.requireCanChange(assignment.role(), target.account());
            roles.end(assignmentId, caller.account().id(), clock.instant());
            return assignment;
        });
    }

    private AccountRoles lockAndResolve(String subject) {
        roles.lockChanges();
        return resolveRoles.of(resolveAccount.resolve(subject)).requireManager();
    }

    private AccountRoles target(UUID accountId) {
        final Account account = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
        return resolveRoles.of(account);
    }

    private static void requireGrantable(AccountRoles target, Role role, Instant expiresAt, Instant now) {
        if (role.isScoped()) {
            throw RoleChangeException.needsScope();
        }
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw RoleChangeException.alreadyExpired();
        }
        if (!target.canHold(role)) {
            throw RoleChangeException.cannotHold();
        }
        if (target.assignments().stream().anyMatch(existing -> existing.role() == role)) {
            throw RoleChangeException.alreadyAssigned();
        }
    }
}
