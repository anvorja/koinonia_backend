package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.Identity;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.shared.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LeadMinistriesUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-29T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final InMemoryScopes scopes = new InMemoryScopes();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ResolveAccountUseCase resolveAccount = new ResolveAccountUseCase(accounts);
    private final ResolveRolesUseCase resolveRoles =
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock);
    private final LeadMinistriesUseCase leaders = new LeadMinistriesUseCase(accounts, scopes,
            new FindScopesUseCase(scopes, roles, accounts, resolveAccount, resolveRoles, clock), resolveAccount,
            resolveRoles, () -> Set.of("boss"), clock);

    @Test
    void whoLeadsAMinistryOrganizesOnlyThatOneAndThePastorsAll() {
        final UUID worship = open(ScopeKind.MINISTRY, "Alabanza");
        final UUID welcome = open(ScopeKind.MINISTRY, "Acogida");
        open(ScopeKind.GROUP, "Grupo Norte");
        final Account ana = store("ana", VerificationStatus.VERIFIED);
        give(ana, Role.MINISTRY_LEADER, worship);
        give(store("guest", VerificationStatus.NOT_STARTED), Role.MINISTRY_LEADER, worship);
        final Account pastor = store("pastor", VerificationStatus.VERIFIED);
        give(pastor, Role.PASTOR, null);
        final Account boss = store("boss", VerificationStatus.NOT_STARTED);
        store("secretary", VerificationStatus.VERIFIED);

        assertThat(leaders.organizer("ana").ministries()).containsOnlyKeys(worship);
        assertThat(leaders.organizer("pastor").ministries()).containsOnlyKeys(worship, welcome);
        assertThat(leaders.ministries().get(worship).leaders()).extracting(Identity::id).containsExactly(ana.id());
        assertThat(leaders.ministries().get(worship).isLedBy(ana.id())).isTrue();
        assertThat(leaders.ministries().get(welcome).leaders()).isEmpty();
        assertThat(leaders.clearers()).containsExactlyInAnyOrder(pastor.id(), boss.id());
        assertThat(leaders.clearer("pastor").id()).isEqualTo(pastor.id());
        assertThatThrownBy(() -> leaders.clearer("ana")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> leaders.organizer("secretary")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> leaders.organizer("guest")).isInstanceOf(DomainException.class);
    }

    private UUID open(ScopeKind kind, String name) {
        final Scope scope = Scope.create(kind, name);
        scopes.save(scope, null, NOW);
        return scope.id();
    }

    private Account store(String subject, VerificationStatus verification) {
        return accounts.createIfAbsent(new Account(UUID.randomUUID(), subject, subject, AccountStatus.ACTIVE,
                verification));
    }

    private void give(Account account, Role role, UUID scope) {
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, scope, null, NOW, null));
    }
}
