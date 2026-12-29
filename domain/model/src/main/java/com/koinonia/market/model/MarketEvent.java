package com.koinonia.market.model;

import java.time.Instant;
import java.util.UUID;

/** Who did what, without texts nor who applied. It is erased with the ad. */
public record MarketEvent(UUID adId, Kind kind, UUID by, Instant at) {
    public enum Kind {
        PROPOSED,
        PUBLISHED,
        REJECTED,
        WITHDRAWN,
        CONFIRMED,
        CLOSED,
        ANSWERED
    }
}
