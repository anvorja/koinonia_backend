package com.koinonia.people.model;

import java.time.LocalDate;

/** Someone whose age is not known is never treated as an adult. */
public final class Age {
    public static final int ADULT = 18;
    private static final int OLDEST = 120;

    private Age() {
    }

    public static boolean isAdult(LocalDate birthDate, LocalDate today) {
        return birthDate != null && years(birthDate, today) >= ADULT;
    }

    /** Anniversaries already reached. Someone born on February 29 has theirs on the 28th in the other years. */
    static int years(LocalDate since, LocalDate today) {
        final int years = today.getYear() - since.getYear();
        return since.plusYears(years).isAfter(today) ? years - 1 : years;
    }

    static void requirePossible(LocalDate birthDate, LocalDate today) {
        if (birthDate != null && (birthDate.isAfter(today) || birthDate.plusYears(OLDEST).isBefore(today))) {
            throw PeopleException.invalid("Revisa la fecha de nacimiento.");
        }
    }
}
