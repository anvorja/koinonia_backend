package com.koinonia.assistant.model;

/**
 * What came back from a company.
 *
 * @param answer {@code null} unless the outcome is {@link Outcome#ANSWERED}
 */
public record Reply(Outcome outcome, Answer answer, Tokens tokens) {
    public static Reply without(Outcome outcome) {
        return new Reply(outcome, null, Tokens.NONE);
    }

    public enum Outcome {
        ANSWERED,
        /** The company did not want to answer, or its answer could not be read. It charges for it. */
        USELESS,
        /** It never started, so it costs nothing. */
        REFUSED,
        /** Nobody knows if it was charged: it counts as the most that it could cost. */
        SILENT
    }
}
