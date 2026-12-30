package com.koinonia.assistant.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything that a company receives. It only chooses: whatever it writes that is not one of the choices is thrown
 * away.
 *
 * @param rules   the same for everyone
 * @param texts   the approved texts, each with its choice
 * @param choices what it may answer, and nothing else
 */
public record Prompt(String rules, String texts, String question, List<String> choices) {
    /** None of the texts answers it. */
    public static final String NONE = "NINGUNO";
    /** It is not about the church. */
    public static final String OUTSIDE = "FUERA";
    private static final String RULES = Texts.read("reglas");
    private static final int LONGEST = 1200;

    public Prompt {
        choices = List.copyOf(choices);
    }

    public static Prompt choosing(Question question, List<Passage> candidates) {
        final StringBuilder texts = new StringBuilder();
        final List<String> choices = new ArrayList<>();
        for (final Passage each : candidates) {
            final String choice = "T" + (choices.size() + 1);
            choices.add(choice);
            final String text = Words.visible(each.text());
            texts.append('[').append(choice).append("] ").append(Words.visible(each.title())).append('\n')
                    .append(text, 0, Math.min(LONGEST, text.length())).append("\n\n");
        }
        choices.add(NONE);
        choices.add(OUTSIDE);
        return new Prompt(RULES, texts.toString().strip(),
                "<pregunta>" + question.forCompany().replace('<', ' ').replace('>', ' ') + "</pregunta>", choices);
    }

    /** The candidate that was chosen; {@code null} for the two that are not a text. */
    public static Passage chosen(String choice, List<Passage> candidates) {
        return NONE.equals(choice) || OUTSIDE.equals(choice) ? null
                : candidates.get(Integer.parseInt(choice.substring(1)) - 1);
    }

    public int letters() {
        return rules.length() + texts.length() + question.length();
    }
}
