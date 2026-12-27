package com.koinonia.prayer.model;

import java.time.Instant;
import java.util.UUID;

/** What others decided about a request, without its text. */
public record PrayerEvent(UUID prayerId, Kind kind, UUID by, Instant when) {
    public enum Kind {
        PUBLISHED,
        RETURNED,
        RECEIVED,
        FLAGGED
    }
}
