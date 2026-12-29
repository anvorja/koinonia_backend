package com.koinonia.newcomers.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who did what, without names, phones nor texts.
 *
 * @param by {@code null} when it was the application
 */
public record WelcomeEvent(UUID welcomeId, Kind kind, UUID by, UUID companionId, Instant when) {

    public enum Kind {
        ASKED,
        /** The team wrote it for a visitor, who allowed it. */
        REGISTERED,
        CORRECTED,
        ASSIGNED,
        RELEASED,
        CONTACTED,
        ENDED,
        WITHDRAWN,
        /** Nobody touched it for months. */
        EXPIRED
    }
}
