package com.koinonia.emergency.model;

final class Texts {
    private Texts() {
    }

    static String required(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw EmergencyException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }

    static String optional(String given, int max, String name) {
        return given == null || given.isBlank() ? null : required(given, 1, max, name);
    }
}
