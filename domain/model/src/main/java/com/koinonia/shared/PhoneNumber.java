package com.koinonia.shared;

import java.util.Optional;
import java.util.regex.Pattern;

/** Kept with the country, so it can be dialed from anywhere. */
public final class PhoneNumber {
    public static final String HELP = "Teléfono: escribe 10 números, o empieza con + y el país.";
    private static final Pattern INTERNATIONAL = Pattern.compile("\\+[1-9]\\d{7,14}");
    private static final Pattern COLOMBIAN = Pattern.compile("[36]\\d{9}");

    private PhoneNumber() {
    }

    public static boolean isNone(String given) {
        return given == null || digits(given).isEmpty();
    }

    /** Empty when it is not a phone number. */
    public static Optional<String> clean(String given) {
        final String digits = given == null ? "" : digits(given);
        if (COLOMBIAN.matcher(digits).matches()) {
            return Optional.of("+57" + digits);
        }
        return INTERNATIONAL.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
    }

    private static String digits(String given) {
        return given.replaceAll("[\\s().-]", "");
    }
}
