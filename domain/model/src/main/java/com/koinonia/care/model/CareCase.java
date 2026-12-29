package com.koinonia.care.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Someone who needs company or help at home. It never says why.
 *
 * @param accountId     {@code null} when the person does not use the application
 * @param recordId      {@code null} when the church keeps no record of the person
 * @param responsibleId {@code null} while the case waits
 * @param talkPending   a visit ended and nobody has asked the person how it went
 */
public record CareCase(UUID id, UUID accountId, UUID recordId, Set<Help> help, CareStatus status, UUID responsibleId,
                       boolean talkPending, Instant createdAt, Instant closedAt, int version) {

    public CareCase {
        help = Set.copyOf(help);
    }

    public static CareCase open(UUID accountId, UUID recordId, Set<Help> help, Instant now) {
        return new CareCase(UUID.randomUUID(), accountId, recordId, required(help), CareStatus.WAITING, null, false,
                now, null, 1);
    }

    public CareCase needing(Set<Help> changed) {
        requireOpen();
        return new CareCase(id, accountId, recordId, required(changed), status, responsibleId, talkPending, createdAt,
                null, version + 1);
    }

    public CareCase giveTo(UUID responsible) {
        requireOpen();
        if (responsible.equals(accountId)) {
            throw CareException.cannotLead();
        }
        return with(CareStatus.ACTIVE, responsible, talkPending, null);
    }

    /** Back to wait for someone else. */
    public CareCase release() {
        requireOpen();
        return with(CareStatus.WAITING, null, talkPending, null);
    }

    public CareCase visited() {
        return with(status, responsibleId, true, closedAt);
    }

    public CareCase talked() {
        requireOpen();
        if (!talkPending) {
            throw CareException.changed();
        }
        return with(status, responsibleId, false, null);
    }

    public CareCase close(Instant now) {
        requireOpen();
        return with(CareStatus.CLOSED, responsibleId, talkPending, now);
    }

    public boolean isOpen() {
        return status != CareStatus.CLOSED;
    }

    public boolean isLedBy(UUID person) {
        return status == CareStatus.ACTIVE && person.equals(responsibleId);
    }

    private CareCase with(CareStatus next, UUID responsible, boolean pending, Instant closed) {
        return new CareCase(id, accountId, recordId, help, next, responsible, pending, createdAt, closed,
                version + 1);
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw CareException.changed();
        }
    }

    private static Set<Help> required(Set<Help> help) {
        if (help == null || help.isEmpty()) {
            throw CareException.invalid("Elige al menos un tipo de ayuda.");
        }
        return help;
    }
}
