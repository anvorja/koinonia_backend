package com.koinonia.api;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Requests of each address in the current minute. It lives in memory, so every server counts its own; the database is
 * not a good place for what anyone can send. Everything is forgotten when the minute ends.
 */
class AddressCounter {
    private static final long MINUTE = 60_000;
    private static final int IPV6_NETWORK_GROUPS = 4;

    private final LongSupplier clock;
    private Map<String, Integer> made = new HashMap<>();
    private long minute;

    AddressCounter(LongSupplier clock) {
        this.clock = clock;
    }

    synchronized int add(String address) {
        final long now = clock.getAsLong() / MINUTE;
        if (now != minute) {
            minute = now;
            made = new HashMap<>();
        }
        return made.merge(networkOf(address), 1, Integer::sum);
    }

    long secondsLeft() {
        return Math.max(1, Math.ceilDiv(MINUTE - clock.getAsLong() % MINUTE, 1000));
    }

    /** One connection owns a whole /64 of IPv6, so its last half does not tell people apart. */
    private static String networkOf(String address) {
        final String[] groups = address.split(":");
        return groups.length == 2 * IPV6_NETWORK_GROUPS
                ? String.join(":", Arrays.copyOf(groups, IPV6_NETWORK_GROUPS)) : address;
    }
}
