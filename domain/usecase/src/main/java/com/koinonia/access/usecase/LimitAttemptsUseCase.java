package com.koinonia.access.usecase;

import com.koinonia.access.model.Account;
import com.koinonia.access.model.AttemptLimit;
import com.koinonia.access.model.LimitedAction;
import com.koinonia.access.model.gateways.AttemptLimits;
import com.koinonia.access.model.gateways.AttemptRepository;
import java.time.Clock;
import java.time.Instant;

/**
 * Stops an account that repeats an action too much. It counts by account and not by address, because the people of
 * the church may share one connection. Call it outside a transaction: a failed attempt must still count.
 */
public class LimitAttemptsUseCase {
    private final AttemptRepository attempts;
    private final AttemptLimits limits;
    private final Clock clock;

    public LimitAttemptsUseCase(AttemptRepository attempts, AttemptLimits limits, Clock clock) {
        this.attempts = attempts;
        this.limits = limits;
        this.clock = clock;
    }

    public void register(Account account, LimitedAction action) {
        final AttemptLimit limit = limits.of(action);
        final Instant now = clock.instant();
        final AttemptRepository.Attempts made = attempts.add(account.id(), action, limit.period(), now);
        limit.check(action, account, made.count(), made.startedAt(), now);
    }
}
