package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Role;
import com.koinonia.access.model.SuperAdminAudience;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.SuperAdminAudienceRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** The super administrator says who may know which account is theirs. */
public class HideSuperAdminsUseCase {
    private static final int MAX_PEOPLE = 200;

    private final AccountRepository accounts;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final SuperAdminAudienceRepository audiences;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public HideSuperAdminsUseCase(AccountRepository accounts, ResolveAccountUseCase resolveAccount,
                                  ResolveRolesUseCase resolveRoles, SuperAdminAudienceRepository audiences,
                                  UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.audiences = audiences;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public boolean mayKnow(AccountRoles viewer) {
        return audiences.find().includes(viewer);
    }

    public boolean mayKnow(String subject) {
        return mayKnow(resolveRoles.ofCaller(resolveAccount.resolve(subject)));
    }

    public View view(String subject) {
        caller(subject);
        final SuperAdminAudience audience = audiences.find();
        return new View(audience.roles(), team().stream()
                .map(each -> new Candidate(each.account(), each.held().stream()
                        .filter(SuperAdminAudience.ELIGIBLE::contains).collect(Collectors.toSet()),
                        audience.people().contains(each.account().id()))).toList());
    }

    /** Someone who left the team is forgotten here too. */
    public void change(String subject, Set<Role> roles, Set<UUID> people) {
        final AccountRoles caller = caller(subject);
        final Set<UUID> team = team().stream().map(each -> each.account().id()).collect(Collectors.toSet());
        final SuperAdminAudience next = new SuperAdminAudience(roles,
                people.stream().filter(team::contains).collect(Collectors.toSet()));
        unitOfWork.run(() -> {
            audiences.save(next, caller.account().id(), clock.instant());
            return next;
        });
    }

    private AccountRoles caller(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireSupervisor();
    }

    private List<AccountRoles> team() {
        return accounts.findWithRoles(clock.instant(), MAX_PEOPLE).stream().map(resolveRoles::of)
                .filter(each -> !each.superAdmin())
                .filter(each -> each.held().stream().anyMatch(SuperAdminAudience.ELIGIBLE::contains)).toList();
    }

    /** @param people everyone who could be chosen */
    public record View(Set<Role> roles, List<Candidate> people) {
    }

    /** @param chosen one by one, whatever their roles are */
    public record Candidate(Account account, Set<Role> roles, boolean chosen) {
    }
}
