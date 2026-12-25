package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.Invitation;
import com.koinonia.access.model.InvitationCode;
import com.koinonia.access.model.InvitationException;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.InvitationRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;

/** Uses an invitation once: the account of whoever has the code becomes verified. */
public class AcceptInvitationUseCase {
    private final AccountRepository accounts;
    private final InvitationRepository invitations;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final LimitAttemptsUseCase limitAttempts;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public AcceptInvitationUseCase(AccountRepository accounts, InvitationRepository invitations,
                                   ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                   LimitAttemptsUseCase limitAttempts, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.invitations = invitations;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.limitAttempts = limitAttempts;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Account accept(String subject, String text) {
        final InvitationCode code = InvitationCode.parse(text).orElseThrow(InvitationException::notValid);
        limitAttempts.register(requireInvitable(resolveAccount.resolve(subject)), LimitedAction.INVITATION_USE);
        return unitOfWork.run(() -> {
            final Account account = requireInvitable(resolveAccount.resolve(subject));
            final Instant now = clock.instant();
            final Invitation invitation = invitations.lockByCodeHash(code.hash())
                    .filter(found -> found.status(now) == Invitation.Status.PENDING)
                    .filter(this::isStillBacked)
                    .orElseThrow(InvitationException::notValid);
            invitations.markUsed(invitation.id(), account.id(), now);
            if (!accounts.changeVerification(new VerificationChange(account.id(), account.verification(),
                    VerificationStatus.VERIFIED, account.id(), invitation.id(), now))) {
                throw InvitationException.alreadyVerified();
            }
            return accounts.findById(account.id()).orElseThrow();
        });
    }

    /** What the church withdrew or rejected is not recovered with a code. */
    private static Account requireInvitable(Account account) {
        return switch (account.verification()) {
            case NOT_STARTED, PENDING -> account;
            case VERIFIED -> throw InvitationException.alreadyVerified();
            case REJECTED, REVOKED -> throw InvitationException.needsReview();
        };
    }

    /** The invitations of someone who lost their responsibility stop working with it. */
    private boolean isStillBacked(Invitation invitation) {
        return accounts.findById(invitation.createdBy()).map(resolveRoles::of).filter(AccountRoles::verifiesPeople)
                .isPresent();
    }
}
