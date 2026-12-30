package com.koinonia.assistant.model;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Which approved text each person read last, so "give me the steps" makes sense. Neither what they asked nor what was
 * answered: only the name of the text, for some minutes and in the memory of the server.
 */
public final class LastShown {
    private static final int MOST = 500;
    private static final Duration FRESH = Duration.ofMinutes(10);

    private final Map<UUID, Shown> shown = new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Shown> eldest) {
            return size() > MOST;
        }
    };

    public synchronized Optional<String> find(UUID account, Instant now) {
        final Shown last = shown.get(account);
        return last == null || last.at.plus(FRESH).isBefore(now) ? Optional.empty() : Optional.of(last.id);
    }

    public synchronized void keep(UUID account, String id, Instant now) {
        shown.put(account, new Shown(id, now));
    }

    private record Shown(String id, Instant at) {
    }
}
