package com.koinonia.assistant.model;

import java.time.Duration;
import java.time.Instant;

/** Stops asking a company that keeps failing, so nobody waits for nothing and nothing is paid twice. */
public final class Breaker {
    private static final int FAILURES = 3;
    private static final Duration REST = Duration.ofMinutes(1);

    private int failures;
    private Instant restsUntil = Instant.MIN;

    public synchronized boolean isOpen(Instant now) {
        return now.isBefore(restsUntil);
    }

    public synchronized void failed(Instant now) {
        failures++;
        if (failures >= FAILURES) {
            // The next failure after the rest opens it again.
            restsUntil = now.plus(REST);
        }
    }

    public synchronized void worked() {
        failures = 0;
        restsUntil = Instant.MIN;
    }
}
