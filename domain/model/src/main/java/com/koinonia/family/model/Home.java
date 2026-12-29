package com.koinonia.family.model;

import java.util.UUID;

/** People who live together. It is not a family, and it never keeps an address. */
public record Home(UUID id, String name) {
    public static final int MAX_MEMBERS = 20;
    private static final int NAME_MIN = 3;
    private static final int NAME_MAX = 60;

    public static Home open(String name) {
        return new Home(UUID.randomUUID(), clean(name));
    }

    public Home rename(String next) {
        return new Home(id, clean(next));
    }

    private static String clean(String name) {
        return Texts.required(name, NAME_MIN, NAME_MAX, "Nombre del hogar");
    }
}
