package com.koinonia.visits.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone wants to be visited. It never says why: an illness or a loss is told in person, not written here.
 *
 * @param accountId {@code null} when the person does not use the application
 * @param recordId  {@code null} when the church keeps no record of the person
 * @param visitorId who goes; {@code null} until someone is chosen
 */
public record Visit(UUID id, UUID accountId, UUID recordId, UUID visitorId, VisitStatus status, Instant createdAt,
                    int version) {

    public static Visit open(UUID accountId, UUID recordId, Instant when) {
        return new Visit(UUID.randomUUID(), accountId, recordId, null, VisitStatus.REQUESTED, when, 1);
    }

    /** Also to send someone else. */
    public Visit assign(UUID visitor) {
        requireOpen();
        if (visitor.equals(accountId)) {
            throw VisitException.cannotVisit();
        }
        return new Visit(id, accountId, recordId, visitor, VisitStatus.ASSIGNED, createdAt, version + 1);
    }

    public Visit close(boolean done) {
        requireOpen();
        if (done && status != VisitStatus.ASSIGNED) {
            throw VisitException.invalid("Primero indica quién hizo la visita.");
        }
        return new Visit(id, accountId, recordId, visitorId, done ? VisitStatus.DONE : VisitStatus.CANCELLED,
                createdAt, version + 1);
    }

    /** The address is only for who goes, and only until the visit ends. */
    public boolean isFor(UUID visitor) {
        return status == VisitStatus.ASSIGNED && visitor.equals(visitorId);
    }

    private void requireOpen() {
        if (!status.isOpen()) {
            throw VisitException.changed();
        }
    }
}
