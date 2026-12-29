package com.koinonia.sharing.model;

import java.time.Instant;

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

    public enum Level {
        URGENT,
        NEEDED,
        /** There is already plenty. */
        ENOUGH
    }
}
