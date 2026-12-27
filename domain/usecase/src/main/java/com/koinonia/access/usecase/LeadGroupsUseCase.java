package com.koinonia.access.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.ScopeRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class LeadGroupsUseCase implements GroupLeaders {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final ScopeRepository scopes;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final SuperAdmins superAdmins;
    private final Clock clock;

    public LeadGroupsUseCase(AccountRepository accounts, RoleAssignmentRepository roles, ScopeRepository scopes,
                             ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                             SuperAdmins superAdmins, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.scopes = scopes;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.superAdmins = superAdmins;
        this.clock = clock;
    }

    @Override
    public Identity approver(String subject) {
        return identity(resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireGroupApprover().account());
    }

    @Override
    public List<UUID> approvers() {
        return Stream.concat(accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream(),
                        superAdmins.subjects().stream().flatMap(subject -> accounts.findBySubject(subject).stream()))
                .distinct().map(resolveRoles::of).filter(AccountRoles::approvesGroups)
                .map(person -> person.account().id()).toList();
    }

    @Override
    public void open(UUID groupId, String name, UUID leaderId, UUID approvedBy) {
        lockAndRequireAble(leaderId);
        final Instant now = clock.instant();
        scopes.save(new Scope(groupId, ScopeKind.GROUP, Scope.cleanName(name)), approvedBy, now);
        give(groupId, leaderId, approvedBy, now);
    }

    @Override
    public void replace(UUID groupId, UUID leaderId, UUID changedBy) {
        lockAndRequireAble(leaderId);
        if (scopes.findAll(List.of(groupId)).stream().noneMatch(scope -> scope.kind() == ScopeKind.GROUP)) {
            throw RoleChangeException.notFound();
        }
        final Instant now = clock.instant();
        roles.endAllIn(groupId, changedBy, now);
        give(groupId, leaderId, changedBy, now);
    }

    private void lockAndRequireAble(UUID leaderId) {
        roles.lockChanges();
        final Account leader = accounts.findById(leaderId).orElseThrow(RoleChangeException::notFound);
        if (!resolveRoles.of(leader).canHold(Role.GROUP_LEADER)) {
            throw RoleChangeException.cannotHold();
        }
    }

    private void give(UUID groupId, UUID leaderId, UUID givenBy, Instant now) {
        roles.save(new RoleAssignment(UUID.randomUUID(), leaderId, Role.GROUP_LEADER, groupId, givenBy, now, null));
    }

    @Override
    public Map<UUID, Led> find(Collection<UUID> groupIds) {
        final List<Scope> open = scopes.findAll(groupIds);
        final List<RoleAssignment> given = roles.findCurrentIn(open.stream().map(Scope::id).toList(),
                clock.instant());
        final Map<UUID, Account> able = accounts.findAll(given.stream().map(RoleAssignment::accountId)
                        .collect(Collectors.toSet())).stream().filter(Account::canUseCommunity)
                .collect(Collectors.toMap(Account::id, Function.identity()));
        return open.stream().collect(Collectors.toMap(Scope::id, scope -> new Led(scope.name(), given.stream()
                .filter(assignment -> scope.id().equals(assignment.scopeId()))
                .filter(assignment -> able.containsKey(assignment.accountId()))
                .map(assignment -> identity(able.get(assignment.accountId()))).toList())));
    }

    @Override
    public List<UUID> ledBy(UUID accountId) {
        return accounts.findById(accountId).map(resolveRoles::of).stream()
                .flatMap(person -> person.responsibilities().stream())
                .filter(assignment -> assignment.role() == Role.GROUP_LEADER).map(RoleAssignment::scopeId).toList();
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
