package com.koinonia.people.model;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Compares names as people do: accents, capitals and spaces do not matter. */
public final class Names {
    private static final int SHARED_WORDS = 2;

    private Names() {
    }

    public static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .strip().replaceAll("\\s+", " ");
    }

    /** Never sure: it only decides when a person must look at both. */
    public static boolean maybeSame(RecordFacts one, RecordFacts other) {
        if (one.email() != null && one.email().equals(other.email())) {
            return true;
        }
        final String name = fold(one.legalName());
        final String otherName = fold(other.legalName());
        if (one.birthDate() == null || other.birthDate() == null) {
            return name.equals(otherName);
        }
        final Set<String> shared = new HashSet<>(Arrays.asList(name.split(" ")));
        shared.retainAll(Arrays.asList(otherName.split(" ")));
        return one.birthDate().equals(other.birthDate()) && shared.size() >= SHARED_WORDS;
    }
}
