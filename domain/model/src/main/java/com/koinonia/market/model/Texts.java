package com.koinonia.market.model;

final class Texts {
    private static final int REASON_MIN = 5;
    private static final int REASON_MAX = 300;

    private Texts() {
    }

    static String required(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw MarketException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }

    static String optional(String given, int min, int max, String name) {
        return given == null || given.isBlank() ? null : required(given, min, max, name);
    }

    static String reason(String given) {
        return required(given, REASON_MIN, REASON_MAX, "Motivo");
    }
}
