package com.koinonia.people.model;

import java.time.LocalDate;
import java.util.regex.Pattern;

/** What a person writes about themselves. Nobody else changes it, and the church does not vouch for it. */
public record PersonalData(String phone, String neighborhood, String about, LocalDate birthDate, String address) {
    public static final int NEIGHBORHOOD_MAX = 80;
    public static final int ABOUT_MAX = 300;
    private static final Pattern INTERNATIONAL = Pattern.compile("\\+[1-9]\\d{7,14}");
    private static final Pattern COLOMBIAN = Pattern.compile("[36]\\d{9}");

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

    /** Kept with the country, so it can be dialed from anywhere. */
    static String cleanPhone(String phone) {
        final String digits = phone == null ? "" : phone.replaceAll("[\\s().-]", "");
        if (digits.isEmpty()) {
            return null;
        }
        if (COLOMBIAN.matcher(digits).matches()) {
            return "+57" + digits;
        }
        if (!INTERNATIONAL.matcher(digits).matches()) {
            throw PeopleException.invalid("Teléfono: escribe 10 números, o empieza con + y el país.");
        }
        return digits;
    }
}
