package com.koinonia.access.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Pastors;
import com.koinonia.access.Protection;
import com.koinonia.access.Protector;
import com.koinonia.access.Supervision;
import com.koinonia.access.VerificationDesk;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.AccountStatus;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.SuperAdmins;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

public class ProtectPeopleUseCase implements Protection, Pastors, VerificationDesk, Supervision {
    private static final int MAX_PEOPLE = 1000;

    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final LimitAttemptsUseCase limitAttempts;
    private final SuperAdmins superAdmins;
    private final Clock clock;

    public ProtectPeopleUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                ResolveRolesUseCase resolveRoles, LimitAttemptsUseCase limitAttempts,
                                SuperAdmins superAdmins, Clock clock) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.limitAttempts = limitAttempts;
        this.superAdmins = superAdmins;
        this.clock = clock;
    }

    @Override
    public Identity reporter(String subject) {
        final Account account = resolveAccount.resolve(subject);
        limitAttempts.register(account, LimitedAction.SAFETY_REPORT);
        return identity(account);
    }

    @Override
    public Protector protector(String subject) {
        return protector(resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireReportReviewer());
    }

    @Override
    public List<Protector> protectors() {
        return team().filter(AccountRoles::attendsReports).map(ProtectPeopleUseCase::protector).toList();
    }

    @Override
    public Pastor pastor(String subject) {
        return pastor(resolveRoles.ofCaller(resolveAccount.resolve(subject)).requirePrayerReviewer());
    }

    @Override
    public List<Pastor> all() {
        return team().filter(AccountRoles::reviewsPrayers).map(ProtectPeopleUseCase::pastor).toList();
    }

    @Override
    public void check(String subject) {
        resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireSupervisor();
    }

    @Override
    public boolean isSupervisor(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).supervises();
    }

    @Override
    public List<UUID> supervisors() {
        return superAdmins.subjects().stream().flatMap(subject -> accounts.findBySubject(subject).stream())
                .map(Account::id).toList();
    }

    @Override
    public List<UUID> churchAdmins() {
        return team().filter(person -> person.held().contains(Role.CHURCH_ADMIN)).map(person -> person.account().id())
                .toList();
    }

    @Override
    public void ask(String subject) {
        limitAttempts.register(resolveAccount.resolve(subject), LimitedAction.VERIFICATION_REQUEST);
    }

    @Override
    public List<UUID> attendants() {
        return team().filter(AccountRoles::verifiesPeople).map(person -> person.account().id()).toList();
    }

    private static Pastor pastor(AccountRoles person) {
        return new Pastor(person.account().id(), person.held().contains(Role.PASTOR));
    }

    private Stream<AccountRoles> team() {
        return Stream.concat(accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream(),
                        superAdmins.subjects().stream().flatMap(subject -> accounts.findBySubject(subject).stream()))
                .distinct().map(resolveRoles::of);
    }

    @Override
    public Optional<Identity> findByCode(String code) {
        final String clean = code == null ? "" : code.strip();
        return clean.length() == Account.CODE_LENGTH ? accounts.findByCode(clean).map(ProtectPeopleUseCase::identity)
                : Optional.empty();
    }

    @Override
    public boolean isSuspended(UUID accountId) {
        return accounts.findById(accountId).filter(account -> account.status() == AccountStatus.SUSPENDED).isPresent();
    }

    private static Protector protector(AccountRoles person) {
        // What they are counts even while a role waits for the second factor.
        return new Protector(identity(person.account()), person.held().contains(Role.PASTOR),
                person.held().contains(Role.CARE_TEAM));
    }

    private static Identity identity(Account account) {
        return new Identity(account.id(), account.displayName(), account.code());
    }
}
