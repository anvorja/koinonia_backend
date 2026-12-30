package com.koinonia.assistant.model;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * "Give me the steps" says nothing alone: it is about what was just answered. It is solved here, without any company,
 * and only with the texts that the person may read.
 */
public final class FollowUp {
    private static final List<Pattern> SAID = Texts.sections("seguimiento").get("SIGUE").stream().map(Pattern::compile)
            .toList();
    private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z0-9]+");
    private static final Pattern COURTESY = Pattern.compile(
            "\\b(por favor|porfa(vor)?|gracias|hola|ok|listo|bueno)\\b");
    /** What someone notes between brackets is not what they ask. */
    private static final Pattern ASIDE = Pattern.compile(
            "\\([^)]*\\)?|\\[[^\\]]*\\]?");
    private static final Pattern STEPS = Pattern.compile("(?m)^1\\. ");
    private static final int MORE = 4;

    private FollowUp() {
    }

    public static boolean is(Question asked) {
        final String plain = COURTESY.matcher(NOT_LETTERS.matcher(
                Words.plain(ASIDE.matcher(asked.text()).replaceAll(" "))).replaceAll(" "))
                .replaceAll(" ").replaceAll("\\s+", " ").strip();
        return SAID.stream().anyMatch(each -> each.matcher(plain).matches());
    }

    /**
     * The steps of the same chapter, and what else it explains.
     *
     * @param last what was shown before
     */
    public static Optional<Passage> of(String last, List<Passage> texts) {
        final Optional<Passage> before = Bank.load().complete(texts).stream().filter(each -> each.id().equals(last))
                .findFirst();
        return before.map(shown -> {
            final List<Passage> chapter = texts.stream().filter(each -> isGuide(each) && shown.hasSamePlace(each))
                    .toList();
            final Passage steps = STEPS.matcher(shown.text()).find() ? shown
                    : chapter.stream().filter(each -> STEPS.matcher(each.text()).find()).findFirst().orElse(shown);
            final String others = chapter.stream().filter(each -> !each.id().equals(steps.id())).limit(MORE)
                    .map(each -> "«" + each.title() + "»").collect(Collectors.joining(", "));
            return others.isEmpty() ? steps : new Passage(steps.id(), steps.title(), steps.source(), steps.text()
                    + "\n\nSobre esto también puedes preguntar: " + others + ".", steps.examples());
        });
    }

    private static boolean isGuide(Passage text) {
        return text.id().startsWith("Manual: ");
    }
}
