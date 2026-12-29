package com.koinonia.trips.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who did what, without any text. It is written once.
 *
 * @param accountId the passenger; {@code null} when it is about the trip
 * @param by        {@code null} when the application did it on its own
 */
public record TripEvent(UUID tripId, UUID accountId, Kind kind, UUID by, Instant when) {
    public enum Kind {
        PUBLISHED,
        EDITED,
        CLOSED,
        CANCELLED,
        CONFIRMED,
        DECLINED,
        DISMISSED,
        LEFT
    }
}
