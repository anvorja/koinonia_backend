package com.koinonia.assistant.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A question that the super administrator asked in test mode, and what the assistant did with it.
 *
 * @param kind    {@code null} when it was stopped, and then the answer says why
 * @param counted how it ended, with the same names as the totals of everyone
 * @param company how long the company took
 * @param model   {@code null} when no company read it
 * @param note    what it should have answered
 */
public record TrialTurn(UUID id, Instant askedAt, String question, Answer.Kind kind, String answer, String source,
                        List<Tally> counted, Duration company, AssistantModel model, long cost, Review review,
                        String note) {
    private static final int NOTE_MAX = 1000;

    public TrialTurn {
        counted = List.copyOf(counted);
    }

    /** @return the note as it is kept; {@code null} without one */
    public static String note(String text) {
        final String clean = text == null ? "" : Words.visible(text).strip();
        if (clean.length() > NOTE_MAX) {
            throw AssistantException.invalid("La nota puede tener hasta " + NOTE_MAX + " letras.");
        }
        return clean.isEmpty() ? null : clean;
    }

    public enum Review {
        PENDING,
        GOOD,
        /** The answer has to be corrected. */
        WRONG
    }
}
