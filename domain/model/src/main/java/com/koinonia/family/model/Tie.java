package com.koinonia.family.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Two adults say they are family, and it only counts when both agree.
 *
 * @param kind      what {@code to} is to {@code from}
 * @param decidedAt when it was last answered or ended; {@code null} while it waits
 */
public record Tie(UUID id, UUID from, UUID to, TieKind kind, TieStatus status, Instant createdAt, Instant decidedAt) {
    public static final int MAX_PER_PERSON = 40;
    /** After a no, nobody insists for a while. */
    public static final Duration REST = Duration.ofDays(30);

    public static Tie propose(UUID from, UUID to, TieKind kind, List<Tie> before, Instant now) {
        if (kind == null) {
            throw FamilyException.invalid("Elige qué es esa persona de ti.");
        }
        before.forEach(each -> each.requireRoom(from, now));
        return new Tie(UUID.randomUUID(), from, to, kind, TieStatus.PENDING, now, null);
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
        return new Tie(id, from, to, kind, next, createdAt, now);
    }

    private void requireRoom(UUID asking, Instant now) {
        if (status == TieStatus.PENDING) {
            throw FamilyException.alreadyThere(asking.equals(from) ? "Ya se lo pediste. Espera su respuesta."
                    : "Esa persona ya te lo pidió. Respóndele en «Familia y hogar».");
        }
        if (status == TieStatus.CONFIRMED) {
            throw FamilyException.alreadyThere("Ya está en tu familia. Para cambiar el parentesco, quítalo primero.");
        }
        if (status == TieStatus.REJECTED && asking.equals(from) && decidedAt.plus(REST).isAfter(now)) {
            throw FamilyException.alreadyThere("Por ahora no puedes pedírselo de nuevo a esta persona.");
        }
    }
}
