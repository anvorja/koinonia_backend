package com.koinonia.people.model;

import java.time.LocalDate;

/** Someone whose age is not known is never treated as an adult. */
public final class Age {
    public static final int ADULT = 18;
    private static final int OLDEST = 120;

    private Age() {
    }

    public static boolean isAdult(LocalDate birthDate, LocalDate today) {
        return birthDate != null && !birthDate.plusYears(ADULT).isAfter(today);
    }

    static void requirePossible(LocalDate birthDate, LocalDate today) {
        if (birthDate != null && (birthDate.isAfter(today) || birthDate.plusYears(OLDEST).isBefore(today))) {
            throw PeopleException.invalid("Revisa la fecha de nacimiento.");
        }
    }
}
