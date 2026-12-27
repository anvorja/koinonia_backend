package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.GroupLeaders;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeadGroupsUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-27T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final InMemoryScopes scopes = new InMemoryScopes();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final LeadGroupsUseCase leaders = new LeadGroupsUseCase(accounts, roles, scopes,
            new ResolveAccountUseCase(accounts),
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock), () -> Set.of("boss"), clock);

    @Test
    void thePastorAndTheAdministratorApproveAndTheSecretaryDoesNot() {
        final Account pastor = store("pastor", VerificationStatus.VERIFIED);
        final Account boss = store("boss", VerificationStatus.NOT_STARTED);
        give(pastor, Role.PASTOR);
        give(store("secretary", VerificationStatus.VERIFIED), Role.SECRETARY);
        assertThat(leaders.approvers()).containsExactlyInAnyOrder(pastor.id(), boss.id());
        assertThat(leaders.approver("pastor").id()).isEqualTo(pastor.id());
        assertThat(leaders.approver("boss").id()).isEqualTo(boss.id());
        assertThatThrownBy(() -> leaders.approver("secretary")).isInstanceOf(DomainException.class);
    }

    @Test
    void anOpenGroupHasItsLeaderUntilTheChurchClosesIt() {
        final Account ana = store("ana", VerificationStatus.VERIFIED);
        final UUID group = UUID.randomUUID();
        leaders.open(group, " Grupo  Norte ", ana.id(), UUID.randomUUID());
        assertThat(roles.locked).isTrue();
        final GroupLeaders.Led led = leaders.find(List.of(group, UUID.randomUUID())).get(group);
        assertThat(led.name()).isEqualTo("Grupo Norte");
        assertThat(led.leaders()).extracting(Identity::id).containsExactly(ana.id());
        assertThat(led.isLedBy(ana.id())).isTrue();
        assertThat(led.isLedBy(UUID.randomUUID())).isFalse();
        assertThat(leaders.ledBy(ana.id())).containsExactly(group);
        assertThat(leaders.ledBy(UUID.randomUUID())).isEmpty();
        scopes.close(group, ana.id(), NOW);
        assertThat(leaders.find(List.of(group))).isEmpty();
    }

    @Test
    void whoIsNotVerifiedDoesNotLead() {
        final Account guest = store("guest", VerificationStatus.NOT_STARTED);
        final UUID group = UUID.randomUUID();
        assertThatThrownBy(() -> leaders.open(group, "Grupo Norte", guest.id(), null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> leaders.open(group, "Grupo Norte", UUID.randomUUID(), null))
                .isInstanceOf(DomainException.class);
        assertThat(scopes.findAll()).isEmpty();
        leaders.open(group, "Grupo Norte", store("ana", VerificationStatus.VERIFIED).id(), null);
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), guest.id(), Role.GROUP_LEADER, group, null, NOW, null));
        assertThat(leaders.find(List.of(group)).get(group).leaders()).extracting(Identity::displayName)
                .containsExactly("ana");
        assertThat(leaders.ledBy(guest.id())).isEmpty();
    }

    @Test
    void anotherPersonTakesTheirPlace() {
        final Account ana = store("ana", VerificationStatus.VERIFIED);
        final Account beto = store("beto", VerificationStatus.VERIFIED);
        final Account guest = store("guest", VerificationStatus.NOT_STARTED);
        final UUID group = UUID.randomUUID();
        assertThatThrownBy(() -> leaders.replace(group, beto.id(), null)).isInstanceOf(DomainException.class);
        leaders.open(group, "Grupo Norte", ana.id(), null);
        assertThatThrownBy(() -> leaders.replace(group, guest.id(), null)).isInstanceOf(DomainException.class);
        leaders.replace(group, beto.id(), ana.id());
        assertThat(leaders.ledBy(ana.id())).isEmpty();
        assertThat(leaders.find(List.of(group)).get(group).leaders()).extracting(Identity::id)
                .containsExactly(beto.id());
    }

    private Account store(String subject, VerificationStatus verification) {
        return accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject, AccountStatus.ACTIVE,
                verification));
    }

    private void give(Account account, Role role) {
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
    }
}
