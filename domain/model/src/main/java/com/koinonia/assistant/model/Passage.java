package com.koinonia.assistant.model;

import java.util.List;

/**
 * Something that the church approved, and the only thing that the assistant can show.
 *
 * @param id       the same for everyone while the text exists
 * @param source   where the church says it; {@code null} when there is no other place
 * @param examples how people ask for it
 */
public record Passage(String id, String title, String source, String text, List<String> examples) {
    public Passage {
        examples = List.copyOf(examples);
    }

    public static Passage of(String kind, String place, String title, String source, String text) {
        return new Passage(idOf(kind, place, title), title, source, text, List.of());
    }

    public static String idOf(String kind, String place, String title) {
        return kind + ": " + place + " / " + title;
    }

    /** Of the same chapter. */
    boolean hasSamePlace(Passage other) {
        return id.startsWith(other.id.substring(0, other.id.indexOf(" / ")) + " / ");
    }

    Passage with(List<String> more) {
        return new Passage(id, title, source, text, more);
    }
}
