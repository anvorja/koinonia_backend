package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.access.RoleHolders;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ViewRoleHoldersUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final RoleHolders holders = new ViewRoleHoldersUseCase(accounts, roles, () -> Set.of("root", "nobody"),
            hide(), Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID root = add("root");
    private final UUID ana = add("ana");
    private final UUID luis = add("luis");

    @Test
    void someoneWithTwoGroupsHasTheRoleOnceAndAnExpiredRoleDoesNotCount() {
        give(ana, Role.GROUP_LEADER, UUID.randomUUID(), null);
        give(ana, Role.GROUP_LEADER, UUID.randomUUID(), null);
        give(ana, Role.SECRETARY, null, null);
        give(luis, Role.PASTOR, null, NOW.minusSeconds(1));

        final RoleHolders.Count count = holders.count();
        assertThat(count.with()).isEqualTo(2);
        assertThat(count.without()).isEqualTo(1);
        assertThat(count.byRole()).hasSize(Role.values().length).containsEntry("SUPER_ADMIN", 1)
                .containsEntry("GROUP_LEADER", 1).containsEntry("SECRETARY", 1).containsEntry("PASTOR", 0);
        assertThat(holders.rolesOf("root", List.of(ana, luis))).containsOnlyKeys(ana);
        assertThat(holders.rolesOf("root", List.of(ana)).get(ana)).containsExactly("SECRETARY", "GROUP_LEADER");
        assertThat(holders.rolesOf("root", List.of(root)).get(root)).containsExactly("SUPER_ADMIN");
    }

    private HideSuperAdminsUseCase hide() {
        final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        return new HideSuperAdminsUseCase(accounts, new ResolveAccountUseCase(accounts),
                new ResolveRolesUseCase(roles, () -> Set.of("root"), () -> true, clock), new InMemoryAudience(), null,
                clock);
    }

    private UUID add(String subject) {
        return accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), subject)).id();
    }

    private void give(UUID account, Role role, UUID scope, Instant until) {
        roles.save(new RoleAssignment(UUID.randomUUID(), account, role, scope, root, NOW.minusSeconds(60), until));
    }
}
