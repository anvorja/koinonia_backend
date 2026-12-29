package com.koinonia.care.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Who did what, without names, addresses nor texts. It is kept forever.
 *
 * @param visitId {@code null} when it is about the whole case
 * @param by      {@code null} when it was the application
 * @param aboutId whom it was given to; {@code null} when there is nobody
 */
public record CareEvent(UUID caseId, UUID visitId, Kind kind, UUID by, UUID aboutId, Instant when) {

    public enum Kind {
        ASKED,
        /** The church wrote it, with the permission of the person. */
        REGISTERED,
        CORRECTED,
        ASSIGNED,
        RELEASED,
        PROPOSED,
        ACCEPTED,
        /** Someone of the team wrote the answer of a person without the application. */
        ACCEPTED_FOR,
        DECLINED,
        CANCELLED,
        /** Someone read the address. */
        ADDRESS_READ,
        PHONE_READ,
        DONE,
        TALKED,
        CLOSED,
        WITHDRAWN,
        ERASED,
        INCIDENT_REPORTED,
        INCIDENT_READ,
        INCIDENT_REVIEWED
    }
}
