package com.koinonia.assistant.api;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * An answer that is ready at once waits as long as one that a company chose, so the time does not tell who looks at the
 * page of the browser which one it was.
 */
@Component
class EvenWait {
    private final Duration least;
    private final Duration more;

    EvenWait(@Value("${koinonia.assistant.least-wait}") Duration least,
             @Value("${koinonia.assistant.wait-spread}") Duration more) {
        if (least.isNegative() || more.isNegative()) {
            throw new IllegalArgumentException("The wait of the assistant cannot be negative");
        }
        this.least = least;
        this.more = more;
    }

    /** @param start of the question, as {@link System#nanoTime()} */
    void until(long start) {
        final long end = start + least.toNanos()
                + (more.isZero() ? 0 : ThreadLocalRandom.current().nextLong(more.toNanos()));
        long left = end - System.nanoTime();
        while (left > 0 && !Thread.currentThread().isInterrupted()) {
            LockSupport.parkNanos(left);
            left = end - System.nanoTime();
        }
    }
}
