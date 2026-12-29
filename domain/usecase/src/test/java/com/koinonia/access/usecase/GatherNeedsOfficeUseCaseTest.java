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

class GatherNeedsOfficeUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final GatherNeedsOfficeUseCase office = new GatherNeedsOfficeUseCase(accounts,
            new ResolveAccountUseCase(accounts),
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock), clock);

    @Test
    void onlyVerifiedPastorsAndTheSecretary() {
        final Account pastor = store("pastor", VerificationStatus.VERIFIED, Role.PASTOR);
        final Account ximena = store("ximena", VerificationStatus.VERIFIED, Role.SECRETARY);
        store("gloria", VerificationStatus.VERIFIED, Role.CARE_TEAM);
        store("guest", VerificationStatus.NOT_STARTED, Role.SECRETARY);
        accounts.createIfAbsent(new Account(UUID.randomUUID(), "boss", "boss", AccountStatus.ACTIVE,
                VerificationStatus.VERIFIED));

        assertThat(office.officers()).extracting(Identity::id).containsExactlyInAnyOrder(pastor.id(), ximena.id());
        assertThat(office.pastors()).extracting(Identity::id).containsExactly(pastor.id());
        assertThat(office.officer("ximena").id()).isEqualTo(ximena.id());
        assertThat(office.pastor("pastor").id()).isEqualTo(pastor.id());
        assertThat(office.isPastor("pastor")).isTrue();
        assertThat(office.isPastor("ximena")).isFalse();
        assertThatThrownBy(() -> office.pastor("ximena")).isInstanceOf(DomainException.class);
        for (final String other : Set.of("gloria", "guest", "boss")) {
            assertThatThrownBy(() -> office.officer(other)).isInstanceOf(DomainException.class);
        }
    }

    private Account store(String subject, VerificationStatus verification, Role role) {
        final Account account = accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject,
                AccountStatus.ACTIVE, verification));
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
        return account;
    }
}
