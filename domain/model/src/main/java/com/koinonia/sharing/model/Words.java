package com.koinonia.sharing.model;

import com.koinonia.shared.PhoneNumber;

/** What people write, within limits. */
final class Words {
    static final int TITLE_MAX = 80;
    static final int TEXT_MAX = 500;
    private static final int MIN = 3;

    private Words() {
    }

    static String title(String given, String name) {
        return required(given, TITLE_MAX, name);
    }

    static String required(String given, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < MIN || clean.length() > max) {
            throw SharingException.invalid(name + ": escribe entre " + MIN + " y " + max + " caracteres.");
        }
        return clean;
    }

    static String optional(String given, String name) {
        return given == null || given.isBlank() ? null : required(given, TEXT_MAX, name);
    }

    static String phone(String given) {
        return PhoneNumber.isNone(given) ? null
                : PhoneNumber.clean(given).orElseThrow(() -> SharingException.invalid(PhoneNumber.HELP));
    }
}
