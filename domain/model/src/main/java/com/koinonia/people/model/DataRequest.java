package com.koinonia.people.model;

import java.time.Instant;
import java.util.UUID;

/** Something a person asks about data that they cannot change by themselves. */
public record DataRequest(UUID id, UUID accountId, Kind kind, String message, Instant createdAt, Status status,
                          String answer, Instant resolvedAt) {
    public static final int TEXT_MAX = 500;
    public static final int MAX_OPEN = 3;
    private static final int TEXT_MIN = 5;

    public static DataRequest open(UUID accountId, Kind kind, String message, Instant now) {
        return new DataRequest(UUID.randomUUID(), accountId, kind,
                Texts.required(message, TEXT_MIN, TEXT_MAX, "Solicitud"), now, Status.OPEN, null, null);
    }

    /** Accepting or not, the person always gets a reason. */
    public DataRequest resolve(boolean accepted, String reason, Instant now) {
        if (status != Status.OPEN) {
            throw PeopleException.alreadyResolved();
        }
        return new DataRequest(id, accountId, kind, message, createdAt,
                accepted ? Status.ACCEPTED : Status.REJECTED,
                Texts.required(reason, TEXT_MIN, TEXT_MAX, "Respuesta"), now);
    }

    public enum Kind {
        CORRECTION,
        DELETION
    }

    public enum Status {
        OPEN,
        ACCEPTED,
        REJECTED
    }
}
