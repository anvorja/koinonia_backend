package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.access.Identity;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GatherWelcomersUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GatherWelcomersUseCase gather = new GatherWelcomersUseCase(accounts,
            new ResolveAccountUseCase(accounts), new ResolveRolesUseCase(roles, () -> Set.of("root"), () -> true,
            clock), () -> Set.of("root"), clock);

    @Test
    void theSuperAdministratorIsToldButAccompaniesNobody() {
        final UUID root = add("root", Role.TECHNICAL_ADMIN);
        final UUID pastor = add("pastor", Role.PASTOR);

        assertThat(gather.team()).extracting(Identity::id).containsExactlyInAnyOrder(root, pastor);
        assertThat(gather.companions()).extracting(Identity::id).containsExactly(pastor);
    }

    private UUID add(String subject, Role role) {
        final Account account = new Account(UUID.randomUUID(), subject, subject, AccountStatus.ACTIVE,
                VerificationStatus.VERIFIED);
        accounts.bySubject.put(subject, account);
        roles.save(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
        return account.id();
    }
}
