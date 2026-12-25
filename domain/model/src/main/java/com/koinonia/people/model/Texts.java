package com.koinonia.people.model;

/** Cleans what people write before checking it. */
final class Texts {
    private Texts() {
    }

    static String optional(String text, int max, String name) {
        final String clean = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        if (clean.length() > max) {
            throw PeopleException.invalid(name + ": usa máximo " + max + " caracteres.");
        }
        return clean.isEmpty() ? null : clean;
    }

    static String required(String text, int min, int max, String name) {
        final String clean = optional(text, max, name);
        if (clean == null || clean.length() < min) {
            throw PeopleException.invalid(name + ": escribe al menos " + min + " caracteres.");
        }
        return clean;
    }
}
