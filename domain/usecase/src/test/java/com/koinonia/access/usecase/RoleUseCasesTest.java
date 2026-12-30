package com.koinonia.access.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.RoleAssignment;
import com.koinonia.access.model.Scope;
import com.koinonia.access.model.ScopeKind;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RoleUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    private final InMemoryRoles roles = new InMemoryRoles();
    private final InMemoryScopes scopes = new InMemoryScopes();
    private final InMemoryAccounts accounts = new InMemoryAccounts(roles);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ResolveAccountUseCase resolveAccount = new ResolveAccountUseCase(accounts);
    private final ResolveRolesUseCase resolveRoles =
            new ResolveRolesUseCase(roles, () -> Set.of("boss"), () -> true, clock);
    private final InMemoryAudience audience = new InMemoryAudience();
    private final HideSuperAdminsUseCase hide = new HideSuperAdminsUseCase(accounts, resolveAccount, resolveRoles,
            audience, new Immediate(), clock);
    private final FindAccountsUseCase find = new FindAccountsUseCase(accounts, roles, () -> Set.of("boss"),
            hide, new LimitAttemptsUseCase(new InMemoryAttempts(), action -> new AttemptLimit(2, Duration.ofMinutes(1)),
                    clock), clock);
    private final ChangeRolesUseCase change = new ChangeRolesUseCase(accounts, roles, scopes, resolveAccount,
            resolveRoles, new Immediate(), clock);
    private final FindScopesUseCase findScopes =
            new FindScopesUseCase(scopes, roles, accounts, resolveAccount, resolveRoles, clock);
    private final ManageScopesUseCase manageScopes = new ManageScopesUseCase(scopes, roles, resolveAccount,
            resolveRoles, findScopes, new Immediate(), clock);

    private Account pastor;
    private Account secretary;
    private Account member;

    @BeforeEach
    void people() {
        pastor = store("pastor", VerificationStatus.VERIFIED);
        secretary = store("secretary", VerificationStatus.VERIFIED);
        member = store("member", VerificationStatus.VERIFIED);
        give(pastor, Role.PASTOR);
        give(secretary, Role.SECRETARY);
    }

    @Test
    void aGivenRoleIsRecordedWithItsAuthorAndWorksUntilItIsRemoved() {
        final RoleAssignment given = change.grant("pastor", member.id(), Role.SECRETARY, null, NOW.plusSeconds(60));
        assertThat(given.grantedBy()).isEqualTo(pastor.id());
        assertThat(given.grantedAt()).isEqualTo(NOW);
        assertThat(roles.locked).isTrue();
        assertThat(rolesOf(member).effective()).containsExactly(Role.SECRETARY);

        change.revoke("pastor", member.id(), given.id());
        assertThat(rolesOf(member).effective()).isEmpty();
    }

    @Test
    void onlyThoseChosenKnowWhoTheSuperAdministratorIs() {
        final Account boss = store("boss", VerificationStatus.VERIFIED);
        give(boss, Role.TECHNICAL_ADMIN);
        final Account admin = store("admin", VerificationStatus.VERIFIED);
        give(admin, Role.CHURCH_ADMIN);
        final ViewRoleHoldersUseCase holders =
                new ViewRoleHoldersUseCase(accounts, roles, () -> Set.of("boss"), hide, clock);

        assertThat(knows(admin, boss)).isTrue();
        assertThat(knows(boss, boss)).isTrue();
        assertThat(knows(pastor, boss)).isFalse();
        assertThat(holders.rolesOf("pastor", List.of(boss.id(), secretary.id()))).containsOnlyKeys(secretary.id());
        assertThat(holders.rolesOf("admin", List.of(boss.id()))).containsOnlyKeys(boss.id());
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> hide.view("admin"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> hide.change("admin", Set.of(), Set.of()));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> hide.change("boss", Set.of(Role.GROUP_LEADER), Set.of()));

        // Someone without any role is told nothing, so choosing them means nothing.
        hide.change("boss", Set.of(), Set.of(pastor.id(), member.id()));
        assertThat(knows(admin, boss)).isFalse();
        assertThat(knows(pastor, boss)).isTrue();
        assertThat(audience.current.people()).containsExactly(pastor.id());
        assertThat(hide.view("boss").people()).filteredOn(HideSuperAdminsUseCase.Candidate::chosen)
                .extracting(each -> each.account().id()).containsExactly(pastor.id());
        assertThat(hide.view("boss").people()).extracting(each -> each.account().id())
                .containsExactlyInAnyOrder(pastor.id(), secretary.id(), admin.id());
    }

    private boolean knows(Account viewer, Account boss) {
        return find.find(rolesOf(viewer), "").stream().anyMatch(each -> each.account().id().equals(boss.id()));
    }

    @Test
    void withoutAuthorityNothingCanBeSeenOrChanged() {
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> find.find(rolesOf(member), "pas"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> change.grant("member", member.id(), Role.PASTOR, null, null));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.revoke("member", pastor.id(), roles.stored.getFirst().id()));
        // An unknown account gets the same answer, so it cannot be used to discover who exists.
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.grant("member", UUID.randomUUID(), Role.PASTOR, null, null));
    }

    @Test
    void nobodyGivesOrRemovesMoreThanTheirRoleAllows() {
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.grant("secretary", member.id(), Role.PASTOR, null, null));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.grant("pastor", member.id(), Role.TECHNICAL_ADMIN, null, null));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.revoke("secretary", pastor.id(), roles.stored.getFirst().id()));
    }

    @Test
    void nobodyChangesTheirOwnRoles() {
        assertRejected("OWN_ROLES", () -> change.grant("pastor", pastor.id(), Role.CARE_TEAM, null, null));
        assertRejected("OWN_ROLES", () -> change.revoke("pastor", pastor.id(), roles.stored.getFirst().id()));
    }

    @Test
    void onlyAnActiveAndVerifiedPersonReceivesAChurchRole() {
        final Account visitor = store("visitor", VerificationStatus.PENDING);
        assertRejected("ACCOUNT_CANNOT_HOLD_ROLE",
                () -> change.grant("pastor", visitor.id(), Role.WELCOME_TEAM, null, null));
        give(secretary, Role.TECHNICAL_ADMIN);
        assertThat(change.grant("secretary", visitor.id(), Role.TECHNICAL_ADMIN, null, null).role())
                .isEqualTo(Role.TECHNICAL_ADMIN);
    }

    @Test
    void impossibleRequestsAreExplained() {
        assertRejected("NOT_FOUND", () -> change.grant("pastor", UUID.randomUUID(), Role.SECRETARY, null, null));
        assertRejected("NOT_FOUND", () -> change.revoke("pastor", member.id(), roles.stored.getLast().id()));
        assertRejected("ROLE_NEEDS_SCOPE", () -> change.grant("pastor", member.id(), Role.GROUP_LEADER, null, null));
        assertRejected("INVALID_EXPIRY", () -> change.grant("pastor", member.id(), Role.SECRETARY, null, NOW));
        assertRejected("ROLE_ALREADY_ASSIGNED",
                () -> change.grant("pastor", secretary.id(), Role.SECRETARY, null, null));
    }

    @Test
    void anExpiredRoleGivesNoAuthorityAndCanBeGivenAgain() {
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), member.id(), Role.PASTOR, null, null,
                NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(1))));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED",
                () -> change.grant("member", secretary.id(), Role.CARE_TEAM, null, null));
        assertThat(change.grant("pastor", member.id(), Role.PASTOR, null, null).role()).isEqualTo(Role.PASTOR);
    }

    @Test
    void managersSeeWhoHasARoleOrSearchForAPerson() {
        assertThat(find.find(rolesOf(pastor), null)).extracting(found -> found.account().displayName())
                .containsExactlyInAnyOrder("pastor", "secretary");
        assertThat(find.find(rolesOf(pastor), " memb ")).singleElement()
                .satisfies(found -> assertThat(found.assignments()).isEmpty());
        assertRejected("SEARCH_TOO_SHORT", () -> find.find(rolesOf(pastor), "m"));
        find.find(rolesOf(pastor), "memb");
        assertRejected("TOO_MANY_ATTEMPTS", () -> find.find(rolesOf(pastor), "memb"));
        assertThat(find.find(rolesOf(pastor), "")).isNotEmpty();
    }

    @Test
    void aLeaderOnlyReachesTheirOwnGroup() {
        final Scope north = manageScopes.create("secretary", ScopeKind.GROUP, "  Grupo   Norte ");
        final Scope centre = manageScopes.create("pastor", ScopeKind.GROUP, "Grupo Centro");
        assertThat(north.name()).isEqualTo("Grupo Norte");
        change.grant("secretary", member.id(), Role.GROUP_LEADER, north.id(), null);
        assertThat(findScopes.find("member", north.id()).leaders()).containsExactly(member);
        assertThat(findScopes.of(rolesOf(member).responsibilities())).containsOnlyKeys(north.id());
        assertRejected("NOT_FOUND", () -> findScopes.find("member", centre.id()));
        assertRejected("NOT_FOUND", () -> findScopes.find("member", UUID.randomUUID()));
        assertThat(findScopes.find("secretary", centre.id()).leaders()).isEmpty();
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manageScopes.rename("member", north.id(), "Mío"));
        assertRejected("ROLE_CHANGE_NOT_ALLOWED", () -> manageScopes.list("member"));
    }

    @Test
    void aScopedRoleNeedsAnOpenScopeOfItsKindAndMayRepeatInOthers() {
        final Scope north = manageScopes.create("pastor", ScopeKind.GROUP, "Norte");
        final Scope centre = manageScopes.create("pastor", ScopeKind.GROUP, "Centro");
        final Scope choir = manageScopes.create("pastor", ScopeKind.MINISTRY, "Coro");
        for (final UUID wrong : new UUID[] {choir.id(), UUID.randomUUID()}) {
            assertRejected("SCOPE_NOT_AVAILABLE",
                    () -> change.grant("pastor", member.id(), Role.GROUP_LEADER, wrong, null));
        }
        assertRejected("SCOPE_NOT_AVAILABLE",
                () -> change.grant("pastor", member.id(), Role.WELCOME_TEAM, north.id(), null));
        change.grant("pastor", member.id(), Role.GROUP_LEADER, north.id(), null);
        assertRejected("ROLE_ALREADY_ASSIGNED",
                () -> change.grant("pastor", member.id(), Role.GROUP_LEADER, north.id(), null));
        assertThat(change.grant("pastor", member.id(), Role.GROUP_LEADER, centre.id(), null).scopeId())
                .isEqualTo(centre.id());
    }

    @Test
    void closingAGroupTakesTheRoleFromItsLeadersOnly() {
        final Scope north = manageScopes.create("pastor", ScopeKind.GROUP, "Norte");
        final Scope centre = manageScopes.create("pastor", ScopeKind.GROUP, "Centro");
        change.grant("pastor", member.id(), Role.GROUP_LEADER, north.id(), null);
        change.grant("pastor", secretary.id(), Role.GROUP_LEADER, centre.id(), null);
        manageScopes.rename("pastor", north.id(), "Norte 2");
        assertThat(manageScopes.list("pastor")).extracting(led -> led.scope().name())
                .containsExactly("Norte 2", "Centro");
        manageScopes.close("pastor", north.id());
        assertThat(rolesOf(member).effective()).isEmpty();
        assertThat(rolesOf(secretary).leads(centre.id())).isTrue();
        assertRejected("NOT_FOUND", () -> manageScopes.close("pastor", north.id()));
        assertRejected("SCOPE_NOT_AVAILABLE",
                () -> change.grant("pastor", member.id(), Role.GROUP_LEADER, north.id(), null));
    }

    private AccountRoles rolesOf(Account account) {
        return resolveRoles.of(account);
    }

    private Account store(String name, VerificationStatus verification) {
        final Account account = new Account(UUID.randomUUID(), name, name, AccountStatus.ACTIVE, verification);
        accounts.bySubject.put(name, account);
        return account;
    }

    private void give(Account account, Role role) {
        roles.stored.add(new RoleAssignment(UUID.randomUUID(), account.id(), role, null, null, NOW, null));
    }

    private static void assertRejected(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                error -> assertThat(error.getCode()).isEqualTo(code));
    }

    private static final class Immediate implements UnitOfWork {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    }
}
