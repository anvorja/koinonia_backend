package com.koinonia.people.model;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

/**
 * What the church has confirmed about a person. It gives no permission and publishes nothing by itself.
 *
 * @param version grows with each change; 0 before the first one
 */
public record OfficialRecord(UUID id, UUID accountId, String legalName, LocalDate birthDate, Membership membership,
                             LocalDate attendingSince, LocalDate memberSince, LocalDate baptizedOn, int version) {
    public static final int NAME_MAX = 120;
    private static final int NAME_MIN = 3;

    /** Checks a new state of the record. */
    public OfficialRecord validate(LocalDate today) {
        Age.requirePossible(birthDate, today);
        if (membership == null) {
            throw PeopleException.invalid("Elige la relación con la iglesia.");
        }
        for (final LocalDate date : Arrays.asList(attendingSince, memberSince, baptizedOn)) {
            if (date != null && (date.isAfter(today) || birthDate != null && date.isBefore(birthDate))) {
                throw PeopleException.invalid("Las fechas deben ser posteriores al nacimiento y no futuras.");
            }
        }
        if (memberSince != null && (membership == Membership.NEWCOMER || membership == Membership.RECOGNIZED)) {
            throw PeopleException.invalid("La fecha de membresía es solo para quien es o fue miembro.");
        }
        return new OfficialRecord(id, accountId, Texts.required(legalName, NAME_MIN, NAME_MAX, "Nombre completo"),
                birthDate, membership, attendingSince, memberSince, baptizedOn, version);
    }
}
