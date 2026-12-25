package com.koinonia.access.usecase;

import com.koinonia.access.model.gateways.AccountRepository;
import com.koinonia.access.model.gateways.CredentialProvider;
import com.koinonia.access.model.gateways.TemporaryAccessRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Ends what nobody used, so neither old passwords nor invented accounts stay around. It can be repeated safely. */
public class CleanAccessUseCase {
    static final Duration TIME_TO_CONFIRM = Duration.ofDays(2);

    private final AccountRepository accounts;
    private final CredentialProvider credentials;
    private final TemporaryAccessRepository temporary;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public CleanAccessUseCase(AccountRepository accounts, CredentialProvider credentials,
                              TemporaryAccessRepository temporary, UnitOfWork unitOfWork, Clock clock) {
        this.accounts = accounts;
        this.credentials = credentials;
        this.temporary = temporary;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** @return how many passwords reached their date */
    public int endTemporaryPasswords() {
        final Instant now = clock.instant();
        return (int) temporary.findExpired(now).stream().filter(id -> unitOfWork.run(() -> end(id, now))).count();
    }

    /** If the provider fails, the date stays and the next time ends it. */
    private boolean end(UUID accountId, Instant now) {
        if (!temporary.removeExpired(accountId, now)) {
            return false;
        }
        accounts.findById(accountId).ifPresent(account -> credentials.expire(account.subject()));
        return true;
    }

    /** Whoever has an account in Koinonía stays, even if they changed their email later and did not confirm it. */
    public int deleteUnconfirmed() {
        final List<String> abandoned = credentials.findUnconfirmed(clock.instant().minus(TIME_TO_CONFIRM)).stream()
                .filter(subject -> accounts.findBySubject(subject).isEmpty()).toList();
        abandoned.forEach(credentials::delete);
        return abandoned.size();
    }
}
