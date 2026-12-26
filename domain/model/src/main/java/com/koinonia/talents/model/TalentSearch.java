package com.koinonia.talents.model;

/** Any of them may be {@code null}. */
public record TalentSearch(TalentCategory category, TalentKind kind, Terms terms, String text,
                           String neighborhood) {
    private static final int MAX = 80;

    public TalentSearch {
        text = Texts.optional(text, MAX, "Búsqueda");
        neighborhood = Texts.optional(neighborhood, MAX, "Barrio");
    }
}
