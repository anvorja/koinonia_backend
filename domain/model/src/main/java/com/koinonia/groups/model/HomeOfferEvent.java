package com.koinonia.groups.model;

import java.time.Instant;
import java.util.UUID;

/** Who did what with the offer of a home. It is erased with the offer. */
public record HomeOfferEvent(UUID offerId, Kind kind, UUID by, Instant when) {
    public enum Kind {
        OFFERED,
        CHANGED,
        PAUSED,
        RESUMED,
        APPROVED,
        RETURNED
    }
}
