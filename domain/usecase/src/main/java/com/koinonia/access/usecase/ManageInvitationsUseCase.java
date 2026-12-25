package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.Invitation;
import com.koinonia.access.model.InvitationCode;
import com.koinonia.access.model.InvitationException;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.InvitationRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Creates, lists and cancels invitations. Every operation needs a role that verifies people. */
public class ManageInvitationsUseCase {
    private static final int LIST_LIMIT = 100;

    private final AccountRepository accounts;
    private final InvitationRepository invitations;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final LimitAttemptsUseCase limitAttempts;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public ManageInvitationsUseCase(AccountRepository accounts, InvitationRepository invitations,
                                    ResolveAccountUseCase resolveAccount, ResolveRolesUseCase resolveRoles,
                                    LimitAttemptsUseCase limitAttempts, Clock clock) {
        this.accounts = accounts;
        this.invitations = invitations;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.limitAttempts = limitAttempts;
        this.clock = clock;
    }

    /** The only moment when the code is known. */
    public Created create(String subject, String invitee) {
        final Account caller = requireVerifier(subject);
        final Invitation invitation = Invitation.create(invitee, caller.id(), clock.instant());
        limitAttempts.register(caller, LimitedAction.INVITATION_CREATION);
        final InvitationCode code = InvitationCode.generate(random);
        invitations.save(invitation, code.hash());
        return new Created(invitation, code);
    }

    public void cancel(String subject, UUID invitationId) {
        final Account caller = requireVerifier(subject);
        if (!invitations.cancel(invitationId, caller.id(), clock.instant())) {
            throw InvitationException.notPending();
        }
    }

    public List<Listed> latest(String subject) {
        requireVerifier(subject);
        final Instant now = clock.instant();
        final List<Invitation> found = invitations.findLatest(LIST_LIMIT);
        final Map<UUID, Account> people = accounts.findAll(found.stream()
                        .flatMap(invitation -> Stream.of(invitation.createdBy(), invitation.usedBy()))
                        .filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Account::id, Function.identity()));
        return found.stream().map(invitation -> new Listed(invitation, invitation.status(now),
                people.get(invitation.createdBy()),
                invitation.usedBy() == null ? null : people.get(invitation.usedBy()))).toList();
    }

    private Account requireVerifier(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireVerifier().account();
    }

    public record Created(Invitation invitation, InvitationCode code) {
    }

    /** @param usedBy account that used it, or {@code null} */
    public record Listed(Invitation invitation, Invitation.Status status, Account createdBy, Account usedBy) {
    }
}
