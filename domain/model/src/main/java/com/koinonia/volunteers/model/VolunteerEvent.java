package com.koinonia.volunteers.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who decided what, without any text. It is written once.
 *
 * @param opportunityId {@code null} for a clearance, which is for every service of its kind
 * @param accountId     who it is about; {@code null} when it is about the service
 * @param risk          of the service or of the clearance
 */
public record VolunteerEvent(UUID opportunityId, UUID accountId, Risk risk, Kind kind, UUID by, Instant when) {
    public enum Kind {
        PUBLISHED,
        EDITED,
        CLOSED,
        CANCELLED,
        ASSIGNED,
        DECLINED,
        DISMISSED,
        LEFT,
        CLEARED,
        CLEARANCE_REVOKED
    }
}
