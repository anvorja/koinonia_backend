package com.koinonia.talents.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Someone asks another person for contact, and that person decides. Phones are never copied here.
 *
 * @param talent    what it was about, as it was written then
 * @param fromPhone the one who asks shares their phone if it is accepted
 * @param toPhone   the one who accepts shares their phone
 * @param answer    what the one who decides wrote; may be {@code null}
 */
public record Connection(UUID id, UUID from, UUID to, String talent, String message, boolean fromPhone,
                         boolean toPhone, ConnectionStatus status, String answer, Instant createdAt,
                         Instant closedAt) {
    /** After a no, nobody insists for a while. */
    public static final Duration REST = Duration.ofDays(30);
    private static final int MESSAGE_MIN = 10;
    private static final int MESSAGE_MAX = 500;

    public static Connection ask(UUID from, Talent talent, String message, boolean sharesPhone,
                                 List<Connection> before, Instant now) {
        final String clean = Texts.required(message, MESSAGE_MIN, MESSAGE_MAX, "Mensaje");
        before.forEach(each -> each.requireRoom(from, now));
        return new Connection(UUID.randomUUID(), from, talent.accountId(), talent.title(), clean, sharesPhone, false,
                ConnectionStatus.PENDING, null, now, null);
    }

    public Connection answer(UUID person, boolean accepted, String text, boolean sharesPhone, Instant now) {
        if (!person.equals(to)) {
            throw TalentException.connectionNotFound();
        }
        if (status != ConnectionStatus.PENDING) {
            throw TalentException.changed();
        }
        return new Connection(id, from, to, talent, message, fromPhone, accepted && sharesPhone,
                accepted ? ConnectionStatus.ACCEPTED : ConnectionStatus.REJECTED,
                Texts.optional(text, MESSAGE_MAX, "Respuesta"), createdAt, now);
    }

    /** Takes back the request, or stops sharing after it was accepted. */
    public Connection end(UUID person, Instant now) {
        final boolean mine = person.equals(from);
        if (!mine && !person.equals(to)) {
            throw TalentException.connectionNotFound();
        }
        if (status != ConnectionStatus.ACCEPTED && !(mine && status == ConnectionStatus.PENDING)) {
            throw TalentException.changed();
        }
        return new Connection(id, from, to, talent, message, false, false,
                status == ConnectionStatus.PENDING ? ConnectionStatus.WITHDRAWN : ConnectionStatus.ENDED, answer,
                createdAt, now);
    }

    public UUID other(UUID person) {
        return person.equals(from) ? to : from;
    }

    /** Whether the other person lets this one see their phone. */
    public boolean showsPhoneTo(UUID person) {
        return status == ConnectionStatus.ACCEPTED && (person.equals(from) ? toPhone : fromPhone);
    }

    private void requireRoom(UUID asking, Instant now) {
        switch (status) {
            case PENDING -> throw TalentException.alreadyAsked(asking.equals(from)
                    ? "Ya le escribiste. Espera su respuesta."
                    : "Esa persona ya te escribió. Respóndele en «Contactos».");
            case ACCEPTED -> throw TalentException.alreadyAsked("Ya están en contacto. Mira «Contactos».");
            case REJECTED, ENDED -> {
                final boolean said = status == ConnectionStatus.ENDED || asking.equals(from);
                if (said && closedAt.plus(REST).isAfter(now)) {
                    throw TalentException.alreadyAsked("Por ahora no puedes escribirle de nuevo a esta persona.");
                }
            }
            default -> {
                // It was taken back: asking again is fine.
            }
        }
    }
}
