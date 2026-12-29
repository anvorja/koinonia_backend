package com.koinonia.volunteers.model;

import com.koinonia.shared.WhatsAppGroup;

final class Texts {
    private Texts() {
    }

    static String required(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw VolunteerException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }

    static String chat(String given) {
        return WhatsAppGroup.isNone(given) ? null : WhatsAppGroup.clean(given)
                .orElseThrow(() -> VolunteerException.invalid(WhatsAppGroup.HELP));
    }

    static String optional(String given, int max, String name) {
        if (given == null || given.isBlank()) {
            return null;
        }
        final String clean = given.strip();
        if (clean.length() > max) {
            throw VolunteerException.invalid(name + ": escribe hasta " + max + " caracteres.");
        }
        return clean;
    }
}
