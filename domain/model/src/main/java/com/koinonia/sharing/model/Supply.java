package com.koinonia.sharing.model;

import java.util.Objects;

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

    /** The same thing, whoever wrote it. */
    public boolean isSame(Supply other) {
        return category == other.category && measure == other.measure && name.equalsIgnoreCase(other.name)
                && Objects.requireNonNullElse(size, "").equalsIgnoreCase(Objects.requireNonNullElse(other.size, ""));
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
