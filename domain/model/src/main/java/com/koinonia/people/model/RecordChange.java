package com.koinonia.people.model;

import java.time.Instant;
import java.util.UUID;

/**
 * One change of an official record, with the whole record as it was left.
 *
 * @param note evidence or reason that supports it
 */
public record RecordChange(OfficialRecord result, String note, UUID changedBy, Instant changedAt) {
    public static final int NOTE_MAX = 300;
    private static final int NOTE_MIN = 5;

    public RecordChange {
        note = Texts.required(note, NOTE_MIN, NOTE_MAX, "Motivo o soporte");
    }
}
