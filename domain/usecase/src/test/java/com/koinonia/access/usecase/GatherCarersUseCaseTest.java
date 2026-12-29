package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.shared.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GatherCarersUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GatherCarersUseCase carers = new GatherCarersUseCase(accounts, new ResolveAccountUseCase(accounts),
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock), clock);

    @Test
    void onlyVerifiedPastorsAndTheCareTeam() {
        final Account pastor = store("pastor", VerificationStatus.VERIFIED, Role.PASTOR);
        final Account gloria = store("gloria", VerificationStatus.VERIFIED, Role.CARE_TEAM);
        store("secretary", VerificationStatus.VERIFIED, Role.SECRETARY);
        store("guest", VerificationStatus.NOT_STARTED, Role.CARE_TEAM);
        accounts.createIfAbsent(new Account(UUID.randomUUID(), "boss", "boss", AccountStatus.ACTIVE,
                VerificationStatus.VERIFIED));

        assertThat(carers.team()).extracting(Identity::id).containsExactlyInAnyOrder(pastor.id(), gloria.id());
        assertThat(carers.carer("gloria").id()).isEqualTo(gloria.id());
        for (final String other : Set.of("secretary", "guest", "boss")) {
            assertThatThrownBy(() -> carers.carer(other)).isInstanceOf(DomainException.class);
        }
    }

    private Account store(String subject, VerificationStatus verification, Role role) {
        final Account account = accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject,
                AccountStatus.ACTIVE, verification));
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
        return account;
    }
}
