package com.koinonia.access.usecase;

import com.koinonia.access.AccountOpener;
import com.koinonia.access.model.AccessException;
import com.koinonia.access.model.Account;
import com.koinonia.access.model.AccountRoles;
import com.koinonia.access.model.InvitationCode;
import com.koinonia.access.model.RoleChangeException;
import com.koinonia.access.model.VerificationChange;
import com.koinonia.access.model.VerificationStatus;
import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.CredentialProvider;
import com.koinonia.access.model.gateways.TemporaryAccessRepository;
import com.koinonia.shared.UnitOfWork;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Creates accounts with a password that only works to choose another one. */
public class OpenAccountUseCase implements AccountOpener {
    /** From one Sunday to the next. */
    static final Duration VALID = Duration.ofDays(7);

    private final AccountRepository accounts;
    private final CredentialProvider credentials;
    private final TemporaryAccessRepository temporary;
    private final ResolveAccountUseCase resolveAccount;
    private final ResolveRolesUseCase resolveRoles;
    private final UnitOfWork unitOfWork;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public OpenAccountUseCase(AccountRepository accounts, CredentialProvider credentials,
                              TemporaryAccessRepository temporary, ResolveAccountUseCase resolveAccount,
                              ResolveRolesUseCase resolveRoles, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.credentials = credentials;
        this.temporary = temporary;
        this.resolveAccount = resolveAccount;
        this.resolveRoles = resolveRoles;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public Opened open(String subject, String email, String name) {
        final Account caller = verifier(subject).account();
        final String password = password();
        final String created = credentials.create(email, name, password)
                .orElseGet(() -> recover(email, password));
        return unitOfWork.run(() -> {
            final Account account = accounts.createIfAbsent(Account.visitor(UUID.randomUUID(), created));
            accounts.updateDisplayName(account.id(), account.rename(shortened(name)).displayName());
            accounts.changeVerification(new VerificationChange(account.id(), account.verification(),
                    VerificationStatus.VERIFIED, caller.id(), null, clock.instant()));
            return new Opened(account.id(), password, expiryOf(account.id()));
        });
    }

    /** An earlier attempt may have stopped after the provider and before our database. */
    private String recover(String email, String password) {
        return credentials.findUnused(email).filter(found -> accounts.findBySubject(found).isEmpty())
                .filter(found -> credentials.renew(found, password)).orElseThrow(AccessException::emailInUse);
    }

    @Override
    public Opened renew(String subject, UUID accountId) {
        final AccountRoles caller = verifier(subject);
        final Account target = accounts.findById(accountId).orElseThrow(RoleChangeException::notFound);
        caller.requireCanVerify(resolveRoles.of(target));
        final String password = password();
        return unitOfWork.run(() -> {
            // The date goes first: it makes whoever is ending the old password wait for the new one.
            final Instant expiresAt = expiryOf(accountId);
            if (!credentials.renew(target.subject(), password)) {
                throw AccessException.alreadyUsed();
            }
            return new Opened(accountId, password, expiresAt);
        });
    }

    @Override
    public boolean hasOwnPassword(String subject, UUID accountId) {
        verifier(subject);
        return !credentials.isUnused(accounts.findById(accountId).orElseThrow(RoleChangeException::notFound).subject());
    }

    private Instant expiryOf(UUID accountId) {
        final Instant expiresAt = clock.instant().plus(VALID);
        temporary.save(accountId, expiresAt);
        return expiresAt;
    }

    private AccountRoles verifier(String subject) {
        return resolveRoles.ofCaller(resolveAccount.resolve(subject)).requireVerifier();
    }

    /** As hard to guess and as easy to type as an invitation. */
    private String password() {
        return InvitationCode.generate(random).formatted();
    }

    private static String shortened(String name) {
        return name.substring(0, Math.min(name.length(), Account.DISPLAY_NAME_MAX));
    }
}
