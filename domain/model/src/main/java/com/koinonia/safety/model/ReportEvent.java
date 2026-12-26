package com.koinonia.safety.model;

import java.time.Instant;
import java.util.UUID;

/** Something the team did about a report. It is never changed. */
public record ReportEvent(UUID reportId, Kind kind, String note, UUID actorId, Instant at) {

    public enum Kind {
        TAKEN,
        NOTE,
        LINKED,
        UNLINKED,
        PROFILE_HIDDEN,
        PROFILE_SHOWN,
        CLOSED,
        REOPENED
    }
}
