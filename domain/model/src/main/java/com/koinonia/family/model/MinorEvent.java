package com.koinonia.family.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Evidence of who authorized the data of a minor, who confirmed it and who ended it. It keeps no data of the minor.
 *
 * @param policy only when the adult authorizes
 * @param note   only when the office acts
 */
public record MinorEvent(UUID minorId, UUID representative, Action action, Integer policy, String note, UUID actor,
                         Instant at) {
    public enum Action {
        AUTHORIZED,
        CONFIRMED,
        REJECTED,
        WITHDRAWN,
        ENDED_BY_OFFICE
    }

    public static MinorEvent of(Minor minor, Action action, String note, UUID actor, Instant now) {
        return new MinorEvent(minor.id(), minor.representative(), action,
                action == Action.AUTHORIZED ? minor.policy() : null, note, actor, now);
    }
}
