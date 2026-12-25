package com.koinonia.access.model;

import java.time.Duration;
import java.time.Instant;

/** How many times an action is allowed in a period, which starts with the first attempt. */
public record AttemptLimit(int attempts, Duration period) {

    public AttemptLimit {
        if (attempts < 1 || period == null || !period.isPositive()) {
            throw new IllegalArgumentException("A limit needs at least one attempt and a positive period");
        }
    }

    /**
     * @param count     attempts of the period, this one included
     * @param startedAt first attempt of the period
     */
    public void check(LimitedAction action, Account account, int count, Instant startedAt, Instant now) {
        if (count > attempts) {
            throw new TooManyAttemptsException(action, account.id(), Duration.between(now, startedAt.plus(period)));
        }
    }
}
