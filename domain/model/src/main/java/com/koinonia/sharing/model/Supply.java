package com.koinonia.sharing.model;

import java.text.Normalizer;
import java.util.Locale;

/** @param size of clothes or diapers; {@code null} for the rest */
public record Supply(Category category, String name, String size, Measure measure) {
    public static final int MOST = 100_000;
    private static final int SIZE_MAX = 20;

    public static Supply of(Category category, String name, String size, Measure measure) {
        if (category == null || measure == null) {
            throw SharingException.invalid("Elige la categoría y cómo se cuenta.");
        }
        final String clean = size == null || size.isBlank() ? null : size.strip();
        if (clean != null && clean.length() > SIZE_MAX) {
            throw SharingException.invalid("Talla: escribe máximo " + SIZE_MAX + " caracteres.");
        }
        return new Supply(category, Words.title(name, "Qué es"), clean, measure);
    }

    public boolean isMedicine() {
        return category == Category.MEDICINES;
    }

    /** The same thing, whoever wrote it: capitals, accents and spaces do not matter. */
    public boolean isSame(Supply other) {
        return category == other.category && measure == other.measure && plain(name).equals(plain(other.name))
                && plain(size).equals(plain(other.size));
    }

    private static String plain(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    public String describe(int quantity) {
        return name + (size == null ? "" : " talla " + size) + ", " + measure.of(quantity);
    }

    static int some(int quantity) {
        if (quantity < 1 || quantity > MOST) {
            throw SharingException.invalid("Cantidad: escribe un número entre 1 y " + MOST + ".");
        }
        return quantity;
    }
}
