package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.ScopeException;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.ScopeRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Gives and removes roles. Who may do it is checked again inside the lock, never with what the client says. */
public class ChangeRolesUseCase {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final ScopeRepository scopes;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ChangeRolesUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                              ScopeRepository scopes, ResolveAccountUseCase resolveAccount,
                              ResolveRolesUseCase resolveRoles, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.scopes = scopes;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /**
     * @param scopeId   group, ministry or sector of a scoped role; {@code null} for the others
     * @param expiresAt moment when the role stops working, or {@code null}
     */
    public RoleAssignment grant(String subject, UUID accountId, Role role, UUID scopeId, Instant expiresAt) {
        return unitOfWork.run(() -> {
            final AccountRoles caller = lockAndResolve(subject);
            final AccountRoles target = target(accountId);
            caller.requireCanChange(role, target);
            final Instant now = clock.instant();
            requireScope(role, scopeId);
            requireGrantable(target, role, scopeId, expiresAt, now);
            final RoleAssignment assignment = new RoleAssignment(UUID.randomUUID(), accountId, role, scopeId,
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
            caller.requireCanChange(assignment.role(), target);
            roles.end(assignmentId, caller.account().id(), clock.instant());
            return assignment;
        });
    }

    private AccountRoles lockAndResolve(String subject) {
        roles.lockChanges();
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireManager();
    }

    private AccountRoles target(UUID accountId) {
        final Account account = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
        return resolveRoles.of(account);
    }

    /** The scope must be open and of the kind that the role leads. */
    private void requireScope(Role role, UUID scopeId) {
        if (scopeId == null) {
            if (role.isScoped()) {
                throw RoleChangeException.needsScope();
            }
        } else if (scopes.findAll(List.of(scopeId)).stream().noneMatch(scope -> scope.kind() == role.scopeKind())) {
            throw ScopeException.doesNotMatchRole();
        }
    }

    private static void requireGrantable(AccountRoles target, Role role, UUID scopeId, Instant expiresAt,
                                         Instant now) {
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw RoleChangeException.alreadyExpired();
        }
        if (!target.canHold(role)) {
            throw RoleChangeException.cannotHold();
        }
        if (target.assignments().stream().anyMatch(existing -> existing.role() == role
                && Objects.equals(existing.scopeId(), scopeId))) {
            throw RoleChangeException.alreadyAssigned();
        }
    }
}
