package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Why a quantity changed. Who receives something never appears here.
 *
 * @param reason {@code null} when the kind already says it
 */
public record Movement(UUID lotId, Kind kind, int change, String reason, UUID by, Instant when) {

    /** @param reason the person has to say why */
    public static Movement explained(UUID lot, Kind kind, int change, String reason, UUID by, Instant now) {
        return new Movement(lot, kind, change, Words.required(reason, Words.TEXT_MAX, "Motivo"), by, now);
    }

    public enum Kind {
        RECEIVED,
        DELIVERED,
        /** Nobody took what was prepared. */
        PUT_BACK,
        COUNTED,
        DISCARDED
    }
}
