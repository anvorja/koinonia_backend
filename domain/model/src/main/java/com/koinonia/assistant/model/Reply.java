package com.koinonia.assistant.model;

import java.util.List;

/**
 * What came back from a company.
 *
 * @param choice one of the prompt; {@code null} unless the outcome is {@link Outcome#ANSWERED}
 */
public record Reply(Outcome outcome, String choice, Tokens tokens) {
    public static Reply without(Outcome outcome) {
        return new Reply(outcome, null, Tokens.NONE);
    }

    /** What is not in the closed list never goes any further. */
    public static Reply of(String choice, List<String> choices, Tokens tokens) {
        return choice != null && choices.contains(choice) ? new Reply(Outcome.ANSWERED, choice, tokens)
                : new Reply(Outcome.USELESS, null, tokens);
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
