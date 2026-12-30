package com.koinonia.access.usecase;

import com.koinonia.access.RoleHolders;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** The roles that were given and have not ended, as in the list of people with roles. */
public class ViewRoleHoldersUseCase implements RoleHolders {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final SuperAdmins superAdmins;
    private final HideSuperAdminsUseCase hideSuperAdmins;
    private final Clock clock;

    public ViewRoleHoldersUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                                  SuperAdmins superAdmins, HideSuperAdminsUseCase hideSuperAdmins, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.superAdmins = superAdmins;
        this.hideSuperAdmins = hideSuperAdmins;
        this.clock = clock;
    }

    @Override
    public Map<UUID, List<String>> rolesOf(String viewer, Collection<UUID> accountIds) {
        final boolean told = hideSuperAdmins.mayKnow(viewer);
        final Map<UUID, List<String>> names = new HashMap<>();
        held(roles.findCurrent(accountIds, clock.instant())).forEach((account, held) -> {
            if (accountIds.contains(account) && (told || !held.contains(Role.SUPER_ADMIN))) {
                names.put(account, held.stream().map(Role::name).toList());
            }
        });
        return names;
    }

    @Override
    public Count count() {
        final Map<UUID, Set<Role>> held = held(roles.findAllCurrent(clock.instant()));
        final Map<String, Integer> byRole = new LinkedHashMap<>();
        Arrays.stream(Role.values()).forEach(role -> byRole.put(role.name(),
                (int) held.values().stream().filter(each -> each.contains(role)).count()));
        return new Count(held.size(), accounts.count() - held.size(), byRole);
    }

    /** The super administrators are named by the server, not by an assignment. */
    private Map<UUID, Set<Role>> held(List<RoleAssignment> assignments) {
        final Map<UUID, Set<Role>> held = new HashMap<>();
        superAdmins.subjects().stream().map(accounts::findBySubject).flatMap(Optional::stream).map(Account::id)
                .forEach(id -> held.put(id, EnumSet.of(Role.SUPER_ADMIN)));
        assignments.forEach(each -> held.computeIfAbsent(each.accountId(), id -> EnumSet.noneOf(Role.class))
                .add(each.role()));
        return held;
    }
}
