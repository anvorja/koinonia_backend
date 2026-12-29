package com.koinonia.access.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.koinonia.shared.ErrorKind;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class AccountRolesTest {
    private static final Instant NOW = Instant.parse("2026-12-25T12:00:00Z");

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SUPER_ADMIN", "PASTOR", "SECRETARY", "CHURCH_ADMIN",
            "TECHNICAL_ADMIN"},
            mode = EnumSource.Mode.EXCLUDE)
    void mostRolesGiveNoAuthorityOverTheRolesOfOthers(Role role) {
        final AccountRoles caller = with(VerificationStatus.VERIFIED, role);
        assertThat(caller.effective()).containsExactly(role);
        assertThatThrownBy(caller::requireManager).isInstanceOf(RoleChangeException.class);
    }

    @Test
    void theTechnicalSideAndThePastoralSideNeverMix() {
        assertThat(with(VerificationStatus.VERIFIED, Role.TECHNICAL_ADMIN).grantable())
                .containsExactly(Role.TECHNICAL_ADMIN);
        assertThat(with(VerificationStatus.VERIFIED, Role.PASTOR).grantable())
                .contains(Role.PASTOR, Role.SECRETARY).doesNotContain(Role.TECHNICAL_ADMIN);
    }

    @Test
    void theChurchAdministratorOnlyChoosesWhoServes() {
        final AccountRoles admin = with(VerificationStatus.VERIFIED, Role.CHURCH_ADMIN);
        assertThat(admin.grantable()).containsExactlyInAnyOrder(Role.PASTOR, Role.SECRETARY, Role.CARE_TEAM,
                Role.WELCOME_TEAM, Role.MINISTRY_LEADER, Role.TERRITORIAL_COORDINATOR, Role.GROUP_LEADER);
        assertThat(admin.verifiesPeople() || admin.attendsReports()
                || admin.reviewsPrayers() || admin.approvesGroups() || admin.visitsPeople()).isFalse();
        assertThat(Stream.of(Role.values()).filter(role -> role.grants().contains(Role.CHURCH_ADMIN)))
                .containsExactly(Role.SUPER_ADMIN);
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        assertThatThrownBy(() -> pastor.requireCanSuspend(admin)).hasMessageContaining("permiso");
        admin.requireCanSuspend(pastor);
        assertThatThrownBy(() -> admin.requireCanSuspend(admin)).isInstanceOf(RoleChangeException.class);
        assertThatThrownBy(() -> admin.requireCanSuspend(with(VerificationStatus.VERIFIED, Role.SUPER_ADMIN)))
                .isInstanceOf(RoleChangeException.class);
        assertThat(with(VerificationStatus.REVOKED, Role.CHURCH_ADMIN).effective()).isEmpty();
    }

    @Test
    void secretaryCannotGiveSensitiveRoles() {
        assertThat(with(VerificationStatus.VERIFIED, Role.SECRETARY).grantable())
                .contains(Role.WELCOME_TEAM)
                .doesNotContain(Role.PASTOR, Role.SECRETARY, Role.CARE_TEAM, Role.TECHNICAL_ADMIN);
    }

    @Test
    void losingTheVerificationLeavesOnlyTheTechnicalRole() {
        assertThat(with(VerificationStatus.REVOKED, Role.PASTOR, Role.TECHNICAL_ADMIN).effective())
                .containsExactly(Role.TECHNICAL_ADMIN);
    }

    @Test
    void aSuspendedAccountHasNoRoles() {
        assertThat(roles(AccountStatus.SUSPENDED, VerificationStatus.VERIFIED, Role.PASTOR, Role.TECHNICAL_ADMIN)
                .effective()).isEmpty();
    }

    @Test
    void aManagerChangesOnlyTheRolesTheyMayGiveAndNeverTheirOwn() {
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR).requireManager();
        final AccountRoles other = with(VerificationStatus.VERIFIED);
        assertThatCode(() -> pastor.requireCanChange(Role.SECRETARY, other)).doesNotThrowAnyException();
        assertThatThrownBy(() -> pastor.requireCanChange(Role.TECHNICAL_ADMIN, other)).hasMessageContaining("permiso");
        assertThatThrownBy(() -> pastor.requireCanChange(Role.SECRETARY, pastor))
                .hasMessageContaining("tus propios roles");
    }

    @Test
    void theSuperAdminGivesAnyRoleAndNobodyTouchesThem() {
        final AccountRoles boss =
                new AccountRoles(Account.visitor(UUID.randomUUID(), "boss"), List.of(), true, true);
        assertThat(boss.effective()).containsExactly(Role.SUPER_ADMIN);
        assertThat(new AccountRoles(with(VerificationStatus.VERIFIED).account(), List.of(), true, true)
                .canUseCommunity()).isFalse();
        assertThat(boss.visitsPeople()).isFalse();
        assertThat(boss.grantable()).contains(Role.PASTOR, Role.TECHNICAL_ADMIN).doesNotContain(Role.SUPER_ADMIN);
        final AccountRoles another =
                new AccountRoles(Account.visitor(UUID.randomUUID(), "other"), List.of(), true, true);
        for (final AccountRoles caller : List.of(another, with(VerificationStatus.VERIFIED, Role.PASTOR))) {
            assertThatThrownBy(() -> caller.requireCanChange(Role.SECRETARY, boss)).hasMessageContaining("permiso");
        }
    }

    @Test
    void noRoleGivesTheSuperAdminOne() {
        assertThat(Role.values()).noneMatch(role -> role.grants().contains(Role.SUPER_ADMIN));
    }

    @Test
    void verifyingSomeoneNeedsAuthorityOverEveryRoleTheyHave() {
        final AccountRoles secretary = with(VerificationStatus.VERIFIED, Role.SECRETARY);
        assertThatCode(() -> secretary.requireCanVerify(with(VerificationStatus.PENDING))).doesNotThrowAnyException();
        assertThatThrownBy(() -> secretary.requireCanVerify(with(VerificationStatus.VERIFIED, Role.PASTOR)))
                .hasMessageContaining("permiso");
        assertThatThrownBy(() -> secretary.requireCanVerify(secretary)).hasMessageContaining("propia verificación");
        assertThatThrownBy(() -> secretary.requireCanVerify(
                new AccountRoles(secretary.account(), List.of(), true, true)))
                .isInstanceOf(RoleChangeException.class);
        assertThatThrownBy(() -> with(VerificationStatus.VERIFIED, Role.TECHNICAL_ADMIN)
                .requireCanVerify(with(VerificationStatus.PENDING))).hasMessageContaining("permiso");
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        final AccountRoles boss =
                new AccountRoles(Account.visitor(UUID.randomUUID(), "boss"), List.of(), true, true);
        assertThatThrownBy(() -> pastor.requireCanVerify(boss)).hasMessageContaining("permiso");
    }

    @Test
    void withoutASecondFactorOnlyThePrivilegedRolesWait() {
        final AccountRoles full = with(VerificationStatus.VERIFIED, Role.PASTOR, Role.GROUP_LEADER);
        final AccountRoles password = new AccountRoles(full.account(), full.assignments(), false, false);
        assertThat(full.needsSecondFactor()).isFalse();
        assertThat(password.held()).containsExactly(Role.PASTOR, Role.GROUP_LEADER);
        assertThat(password.effective()).containsExactly(Role.GROUP_LEADER);
        assertThat(password.needsSecondFactor()).isTrue();
        assertThat(password.canUseCommunity()).isTrue();
        assertThatThrownBy(password::requireManager).hasMessageContaining("segundo paso");
        final AccountRoles boss = new AccountRoles(Account.visitor(UUID.randomUUID(), "boss"), List.of(), true, false);
        assertThat(boss.canUseCommunity()).isFalse();
    }

    @Test
    void suspendingNeedsAuthorityOverEveryRole() {
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        assertThatCode(() -> pastor.requireCanSuspend(with(VerificationStatus.VERIFIED, Role.PASTOR)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> pastor.requireCanSuspend(pastor)).hasMessageContaining("propia cuenta");
        assertThatThrownBy(() -> pastor.requireCanSuspend(with(VerificationStatus.NOT_STARTED, Role.TECHNICAL_ADMIN)))
                .hasMessageContaining("permiso");
        assertThatThrownBy(() -> with(VerificationStatus.VERIFIED, Role.SECRETARY)
                .requireCanSuspend(with(VerificationStatus.VERIFIED))).hasMessageContaining("permiso");
    }

    @Test
    void leadingAGroupStopsWithTheVerificationAndNeverReachesOthers() {
        final AccountRoles leader = with(VerificationStatus.VERIFIED, Role.GROUP_LEADER, Role.WELCOME_TEAM);
        final UUID own = leader.assignments().getFirst().scopeId();
        assertThat(leader.leads(own)).isTrue();
        assertThat(leader.leads(UUID.randomUUID())).isFalse();
        assertThat(leader.managedKinds()).isEmpty();
        assertThat(new AccountRoles(new Account(leader.account().id(), "ana", "Ana", AccountStatus.ACTIVE,
                VerificationStatus.REVOKED), leader.assignments(), false, true).leads(own)).isFalse();
    }

    @Test
    void onlyWhoChoosesTheLeadersManagesTheScopes() {
        assertThat(with(VerificationStatus.VERIFIED, Role.SECRETARY).requireScopeManager().managedKinds())
                .containsExactlyInAnyOrder(ScopeKind.values());
        assertThatThrownBy(() -> with(VerificationStatus.VERIFIED, Role.TECHNICAL_ADMIN).requireScopeManager())
                .hasMessageContaining("permiso");
        for (final String name : new String[] {null, " a ", "a".repeat(81)}) {
            assertThatThrownBy(() -> Scope.create(ScopeKind.GROUP, name)).isInstanceOf(ScopeException.class);
        }
        assertThat(ScopeException.nameTaken().getKind()).isEqualTo(ErrorKind.CONFLICT);
    }

    @Test
    void whoSpeaksForTheChurchDependsOnTheRole() {
        final AccountRoles team = with(VerificationStatus.VERIFIED, Role.WELCOME_TEAM);
        assertThat(team.requireWelcomeWriter()).isSameAs(team);
        assertThatThrownBy(team::requireWelcomeApprover).hasMessageContaining("permiso");
        assertThatThrownBy(team::requireAgendaEditor).hasMessageContaining("permiso");
        final AccountRoles secretary = with(VerificationStatus.VERIFIED, Role.SECRETARY);
        assertThat(secretary.requireAgendaEditor().requireWelcomeWriter()).isSameAs(secretary);
        assertThat(secretary.approvesWelcome()).isFalse();
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        assertThat(pastor.requireWelcomeApprover().requireAgendaEditor()).isSameAs(pastor);
        assertThatThrownBy(with(VerificationStatus.VERIFIED, Role.TECHNICAL_ADMIN)::requireWelcomeWriter)
                .hasMessageContaining("permiso");
    }

    @Test
    void aReasonNeverConfirmsWhetherAnAccountExists() {
        assertThat(RoleChangeException.notFound()).satisfies(error -> {
            assertThat(error.getKind()).isEqualTo(ErrorKind.NOT_FOUND);
            assertThat(error.getMessage()).doesNotContain("cuenta");
        });
        assertThat(Stream.of(RoleChangeException.alreadyAssigned(), RoleChangeException.cannotHold(),
                RoleChangeException.verificationUnchanged())
                .map(RoleChangeException::getKind)).containsOnly(ErrorKind.CONFLICT);
        assertThat(Stream.of(RoleChangeException.needsScope(), RoleChangeException.alreadyExpired(),
                RoleChangeException.shortSearch()).map(RoleChangeException::getKind)).containsOnly(ErrorKind.INVALID);
    }

    @Test
    void anAssignmentStopsAtItsExpiryAndNeedsTheRightScope() {
        final UUID any = UUID.randomUUID();
        final RoleAssignment assignment =
                new RoleAssignment(any, any, Role.PASTOR, null, null, NOW, NOW.plusSeconds(1));
        assertThat(assignment.isCurrent(NOW)).isTrue();
        assertThat(assignment.isCurrent(NOW.plusSeconds(1))).isFalse();
        assertThatThrownBy(() -> new RoleAssignment(any, any, Role.GROUP_LEADER, null, null, NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RoleAssignment(any, any, Role.PASTOR, any, null, NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void onlyThePastorsDecideAboutGroupsAndPrayers() {
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        assertThat(pastor.requireGroupApprover().requirePrayerReviewer().requireReportReviewer()).isSameAs(pastor);
        final AccountRoles secretary = with(VerificationStatus.VERIFIED, Role.SECRETARY);
        assertThatThrownBy(secretary::requireGroupApprover).hasMessageContaining("permiso");
        assertThatThrownBy(secretary::requirePrayerReviewer).hasMessageContaining("permiso");
        assertThatThrownBy(secretary::requireReportReviewer).hasMessageContaining("permiso");
        assertThat(with(VerificationStatus.VERIFIED, Role.TECHNICAL_ADMIN).approvesGroups()).isFalse();
    }

    @Test
    void aMinistryLeaderAsksForPeopleAndOnlyThePastorsClearThem() {
        final AccountRoles pastor = with(VerificationStatus.VERIFIED, Role.PASTOR);
        assertThat(pastor.requireServiceOrganizer().requireVolunteerClearer()).isSameAs(pastor);
        final AccountRoles leader = with(VerificationStatus.VERIFIED, Role.MINISTRY_LEADER);
        assertThat(leader.requireServiceOrganizer()).isSameAs(leader);
        assertThatThrownBy(leader::requireVolunteerClearer).hasMessageContaining("permiso");
        final AccountRoles secretary = with(VerificationStatus.VERIFIED, Role.SECRETARY);
        assertThatThrownBy(secretary::requireServiceOrganizer).hasMessageContaining("permiso");
    }

    private static AccountRoles with(VerificationStatus verification, Role... roles) {
        return roles(AccountStatus.ACTIVE, verification, roles);
    }

    private static AccountRoles roles(AccountStatus status, VerificationStatus verification, Role... roles) {
        final Account account = new Account(UUID.randomUUID(), "ana", "Ana", status, verification);
        final List<RoleAssignment> assignments = Stream.of(roles)
                .map(role -> new RoleAssignment(UUID.randomUUID(), account.id(), role,
                        role.isScoped() ? UUID.randomUUID() : null, null, NOW, null)).toList();
        return new AccountRoles(account, assignments, false, true);
    }

    @Test
    void onlyPastorsAndTheCareTeamArrangeHelpAtHome() {
        assertThat(with(VerificationStatus.VERIFIED, Role.CARE_TEAM).requireCarer().caresAtHome()).isTrue();
        assertThat(with(VerificationStatus.VERIFIED, Role.PASTOR).caresAtHome()).isTrue();
        final AccountRoles owner = with(VerificationStatus.VERIFIED, Role.SUPER_ADMIN);
        assertThatThrownBy(owner::requireCarer).isInstanceOf(RoleChangeException.class);
    }

    @Test
    void onlyPastorsAndTheSecretaryReadWhatPeopleNeed() {
        assertThat(with(VerificationStatus.VERIFIED, Role.SECRETARY).requireNeedsOfficer().isPastor()).isFalse();
        assertThat(with(VerificationStatus.VERIFIED, Role.PASTOR).requirePastor().attendsNeeds()).isTrue();
        final AccountRoles owner = with(VerificationStatus.VERIFIED, Role.SUPER_ADMIN);
        assertThatThrownBy(owner::requireNeedsOfficer).isInstanceOf(RoleChangeException.class);
        assertThatThrownBy(owner::requirePastor).isInstanceOf(RoleChangeException.class);
    }

    @Test
    void theWelcomeTeamAccompaniesAndAPastorCoordinates() {
        final AccountRoles team = with(VerificationStatus.VERIFIED, Role.WELCOME_TEAM);
        assertThat(team.requireWelcomer().coordinatesWelcome()).isFalse();
        assertThat(with(VerificationStatus.VERIFIED, Role.PASTOR).requireWelcomer().coordinatesWelcome()).isTrue();
        final AccountRoles leader = with(VerificationStatus.VERIFIED, Role.GROUP_LEADER);
        assertThat(leader.welcomesPeople()).isFalse();
        assertThatThrownBy(leader::requireWelcomer).isInstanceOf(RoleChangeException.class);
    }
}
