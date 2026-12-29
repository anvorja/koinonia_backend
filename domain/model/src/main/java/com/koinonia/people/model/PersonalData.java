package com.koinonia.people.model;

import com.koinonia.shared.PhoneNumber;
import java.time.LocalDate;

/** What a person writes about themselves. Nobody else changes it, and the church does not vouch for it. */
public record PersonalData(String phone, String neighborhood, String about, LocalDate birthDate, String address) {
    public static final int NEIGHBORHOOD_MAX = 80;
    public static final int ABOUT_MAX = 300;

    public static PersonalData write(String phone, String neighborhood, String about, LocalDate birthDate,
                                     String address, LocalDate today) {
        Age.requirePossible(birthDate, today);
        if (birthDate != null && !Age.isAdult(birthDate, today)) {
            throw PeopleException.underage();
        }
        return new PersonalData(cleanPhone(phone), Texts.optional(neighborhood, NEIGHBORHOOD_MAX, "Barrio"),
                Texts.optional(about, ABOUT_MAX, "Sobre ti"), birthDate,
                Texts.optional(address, RecordFacts.ADDRESS_MAX, "Dirección"));
    }

    static String cleanPhone(String phone) {
        return PhoneNumber.isNone(phone) ? null
                : PhoneNumber.clean(phone).orElseThrow(() -> PeopleException.invalid(PhoneNumber.HELP));
    }
}
