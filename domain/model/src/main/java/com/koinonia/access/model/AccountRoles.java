package com.koinonia.access.model;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An account with its current role assignments, and what they allow right now.
 *
 * @param superAdmin   whether the server configuration names this account as super administrator
 * @param secondFactor whether the session proved a second factor; {@code true} when there is no session to judge,
 *                     as when looking at the account of another person
 */
public record AccountRoles(Account account, List<RoleAssignment> assignments, boolean superAdmin,
                           boolean secondFactor) {

    public AccountRoles {
        assignments = List.copyOf(assignments);
    }

    /** Roles the person has today: a suspended account has none, and neither does one that is no longer verified. */
    public Set<Role> held() {
        final Stream<Role> configured = superAdmin ? Stream.of(Role.SUPER_ADMIN) : Stream.empty();
        return Stream.concat(configured, assignments.stream().map(RoleAssignment::role)).filter(this::canHold)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    /** Roles that work right now. Without a second factor the privileged ones wait. */
    public Set<Role> effective() {
        return held().stream().filter(role -> secondFactor || !role.needsSecondFactor())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    public boolean needsSecondFactor() {
        return !effective().equals(held());
    }

    /** The super administrator only runs the platform: to take part, that person has an account of their own. */
    public boolean canUseCommunity() {
        return !superAdmin && account.canUseCommunity();
    }

    public Set<Role> grantable() {
        return effective().stream().map(Role::grants).flatMap(Collection::stream)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Role.class)));
    }

    /** Kinds of scopes this person creates, renames and closes: those whose leaders they may choose. */
    public Set<ScopeKind> managedKinds() {
        return grantable().stream().map(Role::scopeKind).filter(Objects::nonNull)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ScopeKind.class)));
    }

    public AccountRoles requireScopeManager() {
        require(!managedKinds().isEmpty());
        return this;
    }

    public void requireManages(ScopeKind kind) {
        require(managedKinds().contains(kind));
    }

    /** Leading one group says nothing about any other. */
    public boolean leads(UUID scopeId) {
        return responsibilities().stream().anyMatch(assignment -> assignment.scopeId().equals(scopeId));
    }

    /** Scoped assignments that work right now. */
    public List<RoleAssignment> responsibilities() {
        final Set<Role> working = effective();
        return assignments.stream().filter(assignment -> assignment.role().isScoped())
                .filter(assignment -> working.contains(assignment.role())).toList();
    }

    public boolean canHold(Role role) {
        return account.status() == AccountStatus.ACTIVE
                && (account.isVerified() || !role.needsVerifiedPerson());
    }

    public boolean verifiesPeople() {
        return effective().stream().anyMatch(Role::verifiesPeople);
    }

    public AccountRoles requireVerifier() {
        require(verifiesPeople());
        return this;
    }

    public boolean visitsPeople() {
        return effective().stream().anyMatch(Role::visitsPeople);
    }

    public boolean suspendsPeople() {
        return effective().stream().anyMatch(Role::suspendsPeople);
    }

    public AccountRoles requireSuspender() {
        require(suspendsPeople());
        return this;
    }

    public boolean closesAccounts() {
        return effective().stream().anyMatch(Role::closesAccounts);
    }

    public AccountRoles requireCloser() {
        require(closesAccounts());
        return this;
    }

    public boolean attendsReports() {
        return effective().stream().anyMatch(Role::attendsReports);
    }

    public AccountRoles requireReportReviewer() {
        require(attendsReports());
        return this;
    }

    public boolean reviewsPrayers() {
        return effective().stream().anyMatch(Role::reviewsPrayers);
    }

    public AccountRoles requirePrayerReviewer() {
        require(reviewsPrayers());
        return this;
    }

    public boolean approvesGroups() {
        return effective().stream().anyMatch(Role::approvesGroups);
    }

    public AccountRoles requireGroupApprover() {
        require(approvesGroups());
        return this;
    }

    public boolean seesWholeCity() {
        return effective().stream().anyMatch(Role::seesWholeCity);
    }

    public AccountRoles requireCityViewer() {
        require(seesWholeCity());
        return this;
    }

    public boolean seesCoverage() {
        return effective().stream().anyMatch(Role::seesCoverage);
    }

    public AccountRoles requireCoverageViewer() {
        require(seesCoverage());
        return this;
    }

    public boolean seesDistribution() {
        return effective().stream().anyMatch(Role::seesDistribution);
    }

    public AccountRoles requireDistributionViewer() {
        require(seesDistribution());
        return this;
    }

    public boolean clearsVolunteers() {
        return effective().stream().anyMatch(Role::clearsVolunteers);
    }

    public AccountRoles requireVolunteerClearer() {
        require(clearsVolunteers());
        return this;
    }

    public boolean organizesService() {
        return effective().stream().anyMatch(Role::organizesService);
    }

    public AccountRoles requireServiceOrganizer() {
        require(organizesService());
        return this;
    }

    public boolean welcomesPeople() {
        return effective().stream().anyMatch(Role::welcomesPeople);
    }

    public AccountRoles requireWelcomer() {
        require(welcomesPeople());
        return this;
    }

    public boolean caresAtHome() {
        return effective().stream().anyMatch(Role::caresAtHome);
    }

    public AccountRoles requireCarer() {
        require(caresAtHome());
        return this;
    }

    public boolean attendsNeeds() {
        return effective().stream().anyMatch(Role::attendsNeeds);
    }

    public AccountRoles requireNeedsOfficer() {
        require(attendsNeeds());
        return this;
    }

    /** Looks at what the community shows, to take away what should not be there. */
    public boolean supervises() {
        return effective().contains(Role.SUPER_ADMIN);
    }

    public AccountRoles requireSupervisor() {
        require(supervises());
        return this;
    }

    /** Only a pastor, never the super administrator. */
    public boolean isPastor() {
        return effective().contains(Role.PASTOR);
    }

    public AccountRoles requirePastor() {
        require(isPastor());
        return this;
    }

    public boolean coordinatesWelcome() {
        return effective().stream().anyMatch(Role::coordinatesWelcome);
    }

    public boolean editsAgenda() {
        return effective().stream().anyMatch(Role::editsAgenda);
    }

    public AccountRoles requireAgendaEditor() {
        require(editsAgenda());
        return this;
    }

    public boolean editsChurch() {
        return effective().stream().anyMatch(Role::editsChurch);
    }

    public AccountRoles requireChurchEditor() {
        require(editsChurch());
        return this;
    }

    public boolean writesWelcome() {
        return effective().stream().anyMatch(Role::writesWelcome);
    }

    public AccountRoles requireWelcomeWriter() {
        require(writesWelcome());
        return this;
    }

    public boolean approvesWelcome() {
        return effective().stream().anyMatch(Role::approvesWelcome);
    }

    public AccountRoles requireWelcomeApprover() {
        require(approvesWelcome());
        return this;
    }

    /** A suspension stops every role of the person, so it needs authority over all of them. */
    public void requireCanSuspend(AccountRoles target) {
        requireSuspender();
        if (account.id().equals(target.account().id())) {
            throw RoleChangeException.ownStatus();
        }
        requireAuthorityOver(target);
    }

    private void requireAuthorityOver(AccountRoles target) {
        if (target.superAdmin()
                || !grantable().containsAll(target.assignments().stream().map(RoleAssignment::role).toList())) {
            throw RoleChangeException.notAllowed();
        }
    }

    /** Tells apart who lacks the permission from who only has to prove their identity better. */
    private void require(boolean allowed) {
        if (!allowed) {
            throw needsSecondFactor() ? RoleChangeException.secondFactorRequired() : RoleChangeException.notAllowed();
        }
    }

    /**
     * Without verification the roles of a person stop working, so changing it needs the same authority as changing
     * every role they have. Otherwise a secretary could leave the church without a pastor.
     */
    public void requireCanVerify(AccountRoles target) {
        requireVerifier();
        if (account.id().equals(target.account().id())) {
            throw RoleChangeException.ownVerification();
        }
        requireAuthorityOver(target);
    }

    /** Someone who may give no role has no business looking at the accounts of others. */
    public AccountRoles requireManager() {
        require(!grantable().isEmpty());
        return this;
    }

    /** Nobody changes their own roles, and nobody at all changes those of a super administrator. */
    public void requireCanChange(Role role, AccountRoles target) {
        if (!grantable().contains(role)) {
            throw RoleChangeException.notAllowed();
        }
        if (account.id().equals(target.account().id())) {
            throw RoleChangeException.ownRoles();
        }
        if (target.superAdmin()) {
            throw RoleChangeException.notAllowed();
        }
    }
}
