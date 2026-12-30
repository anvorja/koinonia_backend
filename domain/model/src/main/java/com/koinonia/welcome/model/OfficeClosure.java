package com.koinonia.welcome.model;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Days in which the office does not attend, although its week says so.
 *
 * @param to     the last day without attention
 * @param reason optional; anyone reads it
 */
public record OfficeClosure(UUID id, LocalDate from, LocalDate to, String reason) {
    static final int REASON_MAX = 200;
    private static final int LONGEST_DAYS = 366;
    private static final int NEAR_DAYS = 7;

    public OfficeClosure validate(LocalDate today) {
        if (from == null || to == null || to.isBefore(from)) {
            throw WelcomeException.invalid("Elige el primer día y el último. El último no puede ser anterior.");
        }
        if (to.isBefore(today)) {
            throw WelcomeException.invalid("Esos días ya pasaron.");
        }
        if (to.isAfter(from.plusDays(LONGEST_DAYS))) {
            throw WelcomeException.invalid("Puedes avisar máximo un año seguido.");
        }
        final String clean = reason == null ? "" : reason.strip().replaceAll("\\s+", " ");
        if (clean.length() > REASON_MAX) {
            throw WelcomeException.invalid("Escribe el motivo en máximo " + REASON_MAX + " letras.");
        }
        return new OfficeClosure(id, from, to, clean);
    }

    public boolean covers(LocalDate day) {
        return !day.isBefore(from) && !day.isAfter(to);
    }

    /** It is today or in the next days, and people should know before they come. */
    public boolean isNear(LocalDate today) {
        return !from.isAfter(today.plusDays(NEAR_DAYS)) && !to.isBefore(today);
    }

    /** As anyone reads it. */
    public String text() {
        return "La secretaría no atiende " + SpanishDates.days(from, to) + ".";
    }
}
