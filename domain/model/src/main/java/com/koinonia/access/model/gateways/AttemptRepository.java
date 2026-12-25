package com.koinonia.access.model.gateways;

import com.koinonia.access.model.LimitedAction;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public interface AttemptRepository {
    /** Counts one more attempt, or starts a new period when the previous one is over. */
    Attempts add(UUID accountId, LimitedAction action, Duration period, Instant now);

    record Attempts(int count, Instant startedAt) {
    }
}
