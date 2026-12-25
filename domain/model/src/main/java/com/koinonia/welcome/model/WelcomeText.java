package com.koinonia.welcome.model;

import java.text.Normalizer;
import java.util.Locale;

/** What one of the first steps says. */
public record WelcomeText(String title, String summary, String body) {
    static final int TITLE_MAX = 80;
    static final int SUMMARY_MAX = 160;
    static final int BODY_MAX = 6000;
    private static final int SLUG_MAX = 60;

    public WelcomeText validate() {
        return new WelcomeText(oneLine(title, TITLE_MAX, "Escribe un título"),
                oneLine(summary, SUMMARY_MAX, "Escribe un resumen"),
                limited(body == null ? "" : body.strip(), BODY_MAX, "Escribe el texto"));
    }

    /** Name for the address, taken from the title: it stays the same if the title changes later. */
    public String slug() {
        final String plain = Normalizer.normalize(title, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        final String cut = plain.length() > SLUG_MAX ? plain.substring(0, SLUG_MAX).replaceAll("-$", "") : plain;
        return cut.isEmpty() ? "texto" : cut;
    }

    private static String oneLine(String text, int max, String message) {
        return limited(text == null ? "" : text.strip().replaceAll("\\s+", " "), max, message);
    }

    private static String limited(String text, int max, String message) {
        if (text.isEmpty() || text.length() > max) {
            throw WelcomeException.invalid(message + ", de máximo " + max + " letras.");
        }
        return text;
    }
}
