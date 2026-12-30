package com.koinonia.assistant.model;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * What a company already chose for the same question, even said with other words. It lives in the memory of the server
 * and is never written down, because the policy says that questions are not kept. It is shared by everyone without
 * showing anything of anyone: the key has the approved texts that the person may read, and the value is one of them.
 */
public final class Remembered {
    private static final int MOST = 500;
    private static final Duration FRESH = Duration.ofHours(24);

    private final Map<String, Kept> kept = new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Kept> eldest) {
            return size() > MOST;
        }
    };

    public synchronized Optional<String> find(String key, Instant now) {
        final Kept found = kept.get(key);
        return found == null || found.at.plus(FRESH).isBefore(now) ? Optional.empty() : Optional.of(found.choice);
    }

    public synchronized void keep(String key, String choice, Instant now) {
        kept.put(key, new Kept(choice, now));
    }

    private record Kept(String choice, Instant at) {
    }
}
