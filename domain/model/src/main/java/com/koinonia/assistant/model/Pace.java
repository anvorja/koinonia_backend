package com.koinonia.assistant.model;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * How long the last answers of a company took. One that was ready at once waits as long as one of them, so neither the
 * browser nor who measures it many times can tell which was which.
 */
public final class Pace {
    private static final int LAST = 60;
    private static final long LEAST = 700;
    /** Nobody waits longer than this for something that is ready. */
    private static final long MOST = 4000;
    private static final long FIRST = 900;
    private static final long FIRST_SPREAD = 500;
    private static final double SPREAD = 0.15;

    private final Deque<Long> took = new ArrayDeque<>();
    private final RandomGenerator random;

    public Pace(RandomGenerator random) {
        this.random = random;
    }

    /** @param company the whole answer, not only what the company took */
    public synchronized void learn(Duration company) {
        if (took.size() == LAST) {
            took.removeFirst();
        }
        took.addLast(Math.clamp(company.toMillis(), LEAST, MOST));
    }

    /** For what was ready: as long as one of the others. */
    public synchronized Duration like() {
        if (took.isEmpty()) {
            return Duration.ofMillis(FIRST + random.nextLong(FIRST_SPREAD));
        }
        final long one = List.copyOf(took).get(random.nextInt(took.size()));
        return Duration.ofMillis(Math.clamp(Math.round(one * (1 + SPREAD * (2 * random.nextDouble() - 1))), LEAST,
                MOST));
    }

    /** For what a company answered: only so the fastest ones do not stand out. */
    public static Duration least() {
        return Duration.ofMillis(LEAST);
    }
}
