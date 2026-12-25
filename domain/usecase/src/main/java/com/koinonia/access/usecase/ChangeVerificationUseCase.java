package com.koinonia.access.usecase;

import com.koinonia.access.CommunityVerifier;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.RoleAssignmentRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.UUID;

/** Someone authorized confirms who a person is, or withdraws it, as when an invitation reached the wrong one. */
public class ChangeVerificationUseCase implements CommunityVerifier {
    private final AccountRepository accounts;
    private final RoleAssignmentRepository roles;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ChangeVerificationUseCase(AccountRepository accounts, RoleAssignmentRepository roles,
                                     ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                     UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.roles = roles;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public void verify(String subject, UUID accountId) {
        change(subject, accountId, true, true);
    }

    @Override
    public boolean wasWithdrawn(UUID accountId) {
        return accounts.findById(accountId).filter(each -> each.verification() == VerificationStatus.REVOKED)
                .isPresent();
    }

    public void change(String subject, UUID accountId, boolean verified) {
        change(subject, accountId, verified, false);
    }

    private void change(String subject, UUID accountId, boolean verified, boolean mayBeDone) {
        unitOfWork.run(() -> {
            // The verification decides which roles work, so both kinds of change wait for each other.
            roles.lockChanges();
            final AccountRoles caller = resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireVerifier();
            final Account target = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
            caller.requireCanVerify(resolveRoles.of(target));
            if (target.isVerified() == verified && mayBeDone) {
                return target.verification();
            }
            if (target.isVerified() == verified) {
                throw RoleChangeException.verificationUnchanged();
            }
            final VerificationStatus next = verified ? VerificationStatus.VERIFIED : VerificationStatus.REVOKED;
            if (!accounts.changeVerification(new VerificationChange(accountId, target.verification(), next,
                    caller.account().id(), null, clock.instant()))) {
                throw RoleChangeException.verificationUnchanged();
            }
            return next;
        });
    }
}
