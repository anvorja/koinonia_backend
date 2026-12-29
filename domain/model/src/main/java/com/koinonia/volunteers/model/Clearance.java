package com.koinonia.volunteers.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * A pastor lets someone do delicate tasks of one kind, for a while.
 *
 * @param basis what the pastor checked, without copies of documents
 * @param until last day that it works
 */
public record Clearance(UUID accountId, Risk risk, String basis, LocalDate until, UUID givenBy, Instant givenAt) {
    private static final int BASIS_MIN = 10;
    private static final int BASIS_MAX = 300;
    private static final int MAX_YEARS = 2;

    public Clearance {
        if (risk == null || !risk.needsClearance()) {
            throw VolunteerException.invalid("Elige para qué tareas la autorizas.");
        }
    }

    public static Clearance give(UUID accountId, Risk risk, String basis, LocalDate until, UUID givenBy,
                                 LocalDate today, Instant now) {
        if (accountId.equals(givenBy)) {
            throw VolunteerException.ownClearance();
        }
        if (until == null || until.isBefore(today) || until.isAfter(today.plusYears(MAX_YEARS))) {
            throw VolunteerException.invalid("Último día: elige uno desde hoy y hasta en " + MAX_YEARS + " años.");
        }
        return new Clearance(accountId, risk, Texts.required(basis, BASIS_MIN, BASIS_MAX, "Qué revisaste"), until,
                givenBy, now);
    }

    public boolean isCurrent(LocalDate today) {
        return !today.isAfter(until);
    }
}
