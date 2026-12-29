package com.koinonia.care.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Something went wrong in a visit. It outlives the case, and whom it is about never reads it.
 *
 * @param personId   account of who was visited; {@code null} without one
 * @param recordId   record of who was visited; {@code null} without one
 * @param aboutId    {@code null} when it is about nobody of the case
 * @param reviewedBy {@code null} until someone attends it
 */
public record Incident(UUID id, UUID caseId, UUID personId, UUID recordId, UUID reportedBy, UUID aboutId, String text,
                       Instant createdAt, UUID reviewedBy, String outcome, Instant reviewedAt) {
    public static final int TEXT_MAX = 1000;
    private static final int TEXT_MIN = 10;

    public static Incident report(CareCase about, UUID reporter, UUID aboutId, String text, Instant now) {
        if (reporter.equals(aboutId)) {
            throw CareException.invalid("Elige a otra persona o «Nadie en particular».");
        }
        return new Incident(UUID.randomUUID(), about.id(), about.accountId(), about.recordId(), reporter, aboutId,
                required(text, "Qué pasó"), now, null, null, null);
    }

    public Incident review(UUID reviewer, String outcome, Instant now) {
        if (isReviewed()) {
            throw CareException.changed();
        }
        return new Incident(id, caseId, personId, recordId, reportedBy, aboutId, text, createdAt, reviewer,
                required(outcome, "Qué se hizo"), now);
    }

    public boolean isReviewed() {
        return reviewedAt != null;
    }

    /** Neither whom it is about nor who was visited. */
    public boolean mayBeReadBy(UUID carer) {
        return !carer.equals(aboutId) && !carer.equals(personId);
    }

    private static String required(String given, String name) {
        final String clean = given == null ? "" : given.strip();
        if (clean.length() < TEXT_MIN || clean.length() > TEXT_MAX) {
            throw CareException.invalid(name + ": escribe entre " + TEXT_MIN + " y " + TEXT_MAX + " caracteres.");
        }
        return clean;
    }

    @Override
    public String toString() {
        return "Incident[" + id + "]";
    }
}
