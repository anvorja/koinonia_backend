package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeException;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.ScopeRepository;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reads groups, ministries and sectors. A leader only sees their own. */
public class FindScopesUseCase {
    private final ScopeRepository scopes;
    private final RoleAssignmentRepository roles;
    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final Clock clock;

    public FindScopesUseCase(ScopeRepository scopes, RoleAssignmentRepository roles, AccountRepository accounts,
                             ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles, Clock clock) {
        this.scopes = scopes;
        this.roles = roles;
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.clock = clock;
    }

    /** For its leaders and for those who choose them. For anyone else it is as if it did not exist. */
    public Led find(String subject, UUID scopeId) {
        final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject));
        return withLeaders(scopes.findAll(List.of(scopeId)).stream()
                .filter(scope -> caller.leads(scopeId) || caller.managedKinds().contains(scope.kind())).toList())
                .stream().findFirst().orElseThrow(ScopeException::notFound);
    }

    /** Scopes of these assignments, by id. */
    public Map<UUID, Scope> of(Collection<RoleAssignment> assignments) {
        return scopes.findAll(assignments.stream().map(RoleAssignment::scopeId).filter(Objects::nonNull)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(Scope::id, Function.identity()));
    }

    List<Led> withLeaders(List<Scope> found) {
        final List<RoleAssignment> given = roles.findCurrentIn(found.stream().map(Scope::id).toList(),
                clock.instant());
        final Map<UUID, Account> people = accounts.findAll(given.stream().map(RoleAssignment::accountId)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(Account::id, Function.identity()));
        return found.stream().map(scope -> new Led(scope, given.stream()
                .filter(assignment -> scope.id().equals(assignment.scopeId()))
                .map(assignment -> people.get(assignment.accountId())).toList())).toList();
    }

    public record Led(Scope scope, List<Account> leaders) {
    }
}
