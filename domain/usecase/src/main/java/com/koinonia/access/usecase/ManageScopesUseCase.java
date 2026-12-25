package com.koinonia.access.usecase;

import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeException;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.ScopeRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Creates, renames and closes groups, ministries and sectors. Only for those who may choose who leads them. */
public class ManageScopesUseCase {
    private final ScopeRepository scopes;
    private final RoleAssignmentRepository roles;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final FindScopesUseCase findScopes;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageScopesUseCase(ScopeRepository scopes, RoleAssignmentRepository roles,
                               ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                               FindScopesUseCase findScopes, UnitOfWork unitOfWork, Clock clock) {
        this.scopes = scopes;
        this.roles = roles;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.findScopes = findScopes;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<FindScopesUseCase.Led> list(String subject) {
        final AccountRoles caller = manager(subject);
        return findScopes.withLeaders(scopes.findAll().stream()
                .filter(scope -> caller.managedKinds().contains(scope.kind())).toList());
    }

    public Scope create(String subject, ScopeKind kind, String name) {
        final AccountRoles caller = manager(subject);
        caller.requireManages(kind);
        final Scope scope = Scope.create(kind, name);
        scopes.save(scope, caller.account().id(), clock.instant());
        return scope;
    }

    public void rename(String subject, UUID scopeId, String name) {
        final AccountRoles caller = manager(subject);
        caller.requireManages(open(scopeId).kind());
        scopes.rename(scopeId, Scope.cleanName(name));
    }

    /** Whoever led it stops doing so in the same step. */
    public void close(String subject, UUID scopeId) {
        unitOfWork.run(() -> {
            // Nobody can receive a role here while it is being closed.
            roles.lockChanges();
            final AccountRoles caller = manager(subject);
            final Scope scope = open(scopeId);
            caller.requireManages(scope.kind());
            final Instant now = clock.instant();
            roles.endAllIn(scopeId, caller.account().id(), now);
            scopes.close(scopeId, caller.account().id(), now);
            return scope;
        });
    }

    private Scope open(UUID scopeId) {
        return scopes.findAll(List.of(scopeId)).stream().findFirst().orElseThrow(ScopeException::notFound);
    }

    private AccountRoles manager(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireScopeManager();
    }
}
