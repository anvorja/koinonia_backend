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

    /** Wider than {@link #maybeSame}: only to suggest records to someone who will compare them. */
    public static boolean couldBe(RecordFacts one, RecordFacts other) {
        final long shared = sharedWords(fold(one.legalName()), fold(other.legalName()));
        return maybeSame(one, other) || shared >= SHARED_WORDS
                || shared > 0 && one.birthDate() != null && one.birthDate().equals(other.birthDate());
    }

    private static long sharedWords(String name, String otherName) {
        final Set<String> shared = new HashSet<>(Arrays.asList(name.split(" ")));
        shared.retainAll(Arrays.asList(otherName.split(" ")));
        return shared.size();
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
        return one.birthDate().equals(other.birthDate()) && sharedWords(name, otherName) >= SHARED_WORDS;
    }
}
