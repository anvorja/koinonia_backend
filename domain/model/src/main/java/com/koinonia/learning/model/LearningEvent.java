package com.koinonia.learning.model;

import java.time.Instant;
import java.util.UUID;

/** Who did what, without texts. It is erased with what it is about. */
public record LearningEvent(UUID subject, Kind kind, UUID by, Instant at) {
    public enum Kind {
        PROPOSED,
        PUBLISHED,
        REJECTED,
        CANCELLED,
        GUESTS_READ,
        ASKED,
        ANSWERED,
        AGREED,
        CLOSED,
        STOPPED
    }
}
