package com.koinonia.family.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Two adults say they are family, and it only counts when both agree.
 *
 * @param kind        what {@code to} is to {@code from}
 * @param decidedAt   when it was last answered or ended; {@code null} while it waits
 * @param confirmedAt since when it counts; {@code null} when it never did
 * @param correction  another kind that one of them proposed; {@code null} when there is none
 */
public record Tie(UUID id, UUID from, UUID to, TieKind kind, TieStatus status, Instant createdAt, Instant decidedAt,
                  Instant confirmedAt, Correction correction) {
    public static final int MAX_PER_PERSON = 40;
    /** After a no, nobody insists for a while. */
    public static final Duration REST = Duration.ofDays(30);

    public static Tie propose(UUID from, UUID to, TieKind kind, List<Tie> before, Instant now) {
        if (kind == null) {
            throw FamilyException.invalid("Elige qué es esa persona de ti.");
        }
        before.forEach(each -> each.requireRoom(from, now));
        return new Tie(UUID.randomUUID(), from, to, kind, TieStatus.PENDING, now, null, null, null);
    }

    public Tie answer(UUID person, boolean accepted, Instant now) {
        if (!person.equals(to)) {
            throw FamilyException.notFound();
        }
        if (status != TieStatus.PENDING) {
            throw FamilyException.changed();
        }
        return with(accepted ? TieStatus.CONFIRMED : TieStatus.REJECTED, now);
    }

    /** Either of them ends it, without asking the other. */
    public Tie end(UUID person, Instant now) {
        if (status == TieStatus.CONFIRMED) {
            return with(TieStatus.ENDED, now);
        }
        if (status == TieStatus.PENDING && person.equals(from)) {
            return with(TieStatus.WITHDRAWN, now);
        }
        throw FamilyException.changed();
    }

    /** Until the other one agrees, the tie stays as it was. @param next what the other person is to this one */
    public Tie correct(UUID person, TieKind next) {
        requireConfirmed();
        if (next == null) {
            throw FamilyException.invalid("Elige qué es esa persona de ti.");
        }
        if (next == kindFor(person)) {
            throw FamilyException.invalid("Ese ya es el parentesco. Elige otro.");
        }
        if (correction != null) {
            throw FamilyException.alreadyThere("Ya hay una corrección esperando respuesta.");
        }
        return with(kind, new Correction(person.equals(from) ? next : next.inverse(), person));
    }

    /** Only the other one accepts it. Whoever asked may take it back by refusing it. */
    public Tie answerCorrection(UUID person, boolean accepted) {
        requireConfirmed();
        if (correction == null || accepted && person.equals(correction.by())) {
            throw FamilyException.changed();
        }
        return with(accepted ? correction.kind() : kind, null);
    }

    /** What the correction would make of the other person; {@code null} when there is none. */
    public TieKind correctionFor(UUID person) {
        return correction == null ? null : person.equals(from) ? correction.kind() : correction.kind().inverse();
    }

    public boolean isOpen() {
        return status == TieStatus.PENDING || status == TieStatus.CONFIRMED;
    }

    public boolean involves(UUID person) {
        return person.equals(from) || person.equals(to);
    }

    public UUID other(UUID person) {
        return person.equals(from) ? to : from;
    }

    /** What the other person is to this one. */
    public TieKind kindFor(UUID person) {
        return person.equals(from) ? kind : kind.inverse();
    }

    private Tie with(TieStatus next, Instant now) {
        return new Tie(id, from, to, kind, next, createdAt, now, next == TieStatus.CONFIRMED ? now : confirmedAt,
                null);
    }

    private Tie with(TieKind nextKind, Correction next) {
        return new Tie(id, from, to, nextKind, status, createdAt, decidedAt, confirmedAt, next);
    }

    private void requireConfirmed() {
        if (status != TieStatus.CONFIRMED) {
            throw FamilyException.changed();
        }
    }

    private void requireRoom(UUID asking, Instant now) {
        if (status == TieStatus.PENDING) {
            throw FamilyException.alreadyThere(asking.equals(from) ? "Ya se lo pediste. Espera su respuesta."
                    : "Esa persona ya te lo pidió. Respóndele en «Familia y hogar».");
        }
        if (status == TieStatus.CONFIRMED) {
            throw FamilyException.alreadyThere("Ya está en tu familia. Para cambiar el parentesco, usa «Corregir».");
        }
        if (status == TieStatus.REJECTED && asking.equals(from) && decidedAt.plus(REST).isAfter(now)) {
            throw FamilyException.alreadyThere("Por ahora no puedes pedírselo de nuevo a esta persona.");
        }
    }

    /** @param kind what {@code to} would be to {@code from} */
    public record Correction(TieKind kind, UUID by) {
    }
}
