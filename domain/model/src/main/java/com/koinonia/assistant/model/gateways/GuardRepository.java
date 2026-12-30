package com.koinonia.assistant.model.gateways;

import com.koinonia.assistant.model.Period;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** What stops an abuse. It is shared by every server and survives a restart. */
public interface GuardRepository {
    Optional<Instant> pausedUntil(UUID accountId, Instant now);

    int pausesSince(UUID accountId, Instant start);

    /** Also forgets the refused questions that led to it. */
    void pause(UUID accountId, Instant since, Instant until);

    /** Counts one more in a single step. The owner is an account, or everyone. */
    Count add(UUID owner, Period period, Instant now);

    /** How many refused questions there are, with this one. */
    int strike(UUID accountId, Duration within, Instant now);

    /**
     * Takes the turn of that person to be answered by a company. Call it with the settings locked.
     *
     * @param until when the turn is free again, if the server stops before {@link #leave}
     * @return {@code false} when they already have a turn, or when there are too many
     */
    boolean enter(UUID accountId, UUID turn, Instant now, Instant until, int most);

    void leave(UUID turn);

    /** Erases the pauses from before that moment, and the counts that no longer matter. */
    void forget(Instant pausesBefore, Instant countsBefore);

    record Count(int made, Instant startedAt) {
    }
}
