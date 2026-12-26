package com.koinonia.visits.model;

import java.time.Instant;
import java.util.UUID;

/** Who did what, kept forever. It never has the address. */
public record VisitEvent(UUID visitId, Kind kind, UUID by, UUID visitorId, Instant when) {

    public enum Kind {
        OPENED,
        ASSIGNED,
        /** Someone read the address. */
        READ,
        DONE,
        CANCELLED
    }
}
