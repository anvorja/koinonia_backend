package com.koinonia.emergency.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who did what, without the person who asked for help, places nor texts. It is kept forever.
 *
 * @param by {@code null} when it was the application
 */
public record EmergencyEvent(UUID emergencyId, Kind kind, UUID by, Instant when) {

    public enum Kind {
        OPENED,
        ZONES_CHANGED,
        PUBLISHED,
        TEAM_ADDED,
        TEAM_REMOVED,
        SENT,
        CANCELLED,
        PLACE_READ,
        DONE,
        CLOSED,
        ERASED
    }
}
