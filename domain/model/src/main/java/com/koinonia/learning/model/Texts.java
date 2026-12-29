package com.koinonia.learning.model;

final class Texts {
    private Texts() {
    }

    static String required(String given, int min, int max, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < min || clean.length() > max) {
            throw LearningException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
        }
        return clean;
    }
}
