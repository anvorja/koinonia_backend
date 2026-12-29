package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.List;

/**
 * What the church asks for today. Anyone reads it, even without an account.
 *
 * @param note {@code null} without one
 */
public record Wanted(Category category, Level level, String note, Instant changedAt) {
    private static final int NOTE_MAX = 160;

    public static Wanted say(Category category, Level level, String note, Instant now) {
        if (category == null || level == null) {
            throw SharingException.invalid("Elige si se necesita.");
        }
        return new Wanted(category, level, note == null || note.isBlank() ? null
                : Words.required(note, NOTE_MAX, "Nota"), now);
    }

    /** @param names what is missing; those that do not fit in the note are left out */
    public static Wanted missing(Category category, boolean urgent, List<String> names, Instant now) {
        final StringBuilder note = new StringBuilder("Sobre todo: ").append(names.getFirst());
        names.stream().skip(1).filter(each -> note.length() + each.length() + 2 <= NOTE_MAX)
                .forEach(each -> note.append(", ").append(each));
        return say(category, urgent ? Level.URGENT : Level.NEEDED, note.toString(), now);
    }

    public enum Level {
        URGENT,
        NEEDED,
        /** There is already plenty. */
        ENOUGH
    }
}
