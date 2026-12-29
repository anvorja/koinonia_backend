package com.koinonia.access;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Public API of the access module: who organizes each ministry, and who lets people do delicate tasks. */
public interface MinistryLeaders {
    /** Every open ministry, with who can lead it today. */
    Map<UUID, Led> ministries();

    /** Those that the caller may organize: the ones they lead, or all of them for a pastor. Fails without any right. */
    Organizer organizer(String subject);

    /** The caller, only if they let people do delicate tasks. Fails otherwise. */
    Identity clearer(String subject);

    /** Everyone who does it today, to tell them that someone waits. */
    List<UUID> clearers();

    record Led(String name, List<Identity> leaders) {
        public boolean isLedBy(UUID accountId) {
            return leaders.stream().anyMatch(leader -> leader.id().equals(accountId));
        }
    }

    record Organizer(UUID id, Map<UUID, Led> ministries) {
    }
}
