package com.koinonia.assistant.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How many times in a row someone only chats. It costs nothing, so it never pauses anyone: the answer just stops
 * inviting to go on. It lives in the memory of the server.
 */
public final class Insistence {
    private static final int MOST = 500;
    private static final int ENOUGH = 3;

    private final Map<UUID, Integer> chats = new LinkedHashMap<>(16, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Integer> eldest) {
            return size() > MOST;
        }
    };

    /** @return whether it is time to stop inviting them to talk */
    public synchronized boolean chatted(UUID account) {
        return chats.merge(account, 1, Integer::sum) >= ENOUGH;
    }

    public synchronized void asked(UUID account) {
        chats.remove(account);
    }
}
