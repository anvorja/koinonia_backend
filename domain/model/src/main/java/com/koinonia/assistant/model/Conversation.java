package com.koinonia.assistant.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Greetings, small talk and questions about the assistant itself. A message is never refused because it has one: each
 * part is read on its own, the social ones are set aside and what is asked about the church goes on.
 */
final class Conversation {
    /** Where one part ends. An hour as 10:30 or a mail are not cut. */
    private static final Pattern END = Pattern.compile("[;!?¿¡\\n,]+|[.:]+(?=\\s|$)"
            + "|\\s+(?i:y|e|pero|luego|después|despues|también|tambien|además|ademas)\\s+");
    /** What closed a part that is no longer there. */
    private static final Pattern LEFT_OVER = Pattern.compile("^[\\s,.;:!?¿¡]+");
    private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z0-9]+");
    private static final Map<Talk, List<Pattern>> RULES = rules();
    private static final Set<String> FILLERS = Set.copyOf(
            Texts.words(Texts.sections("conversacion").get("MULETILLAS")));

    private static final List<Pattern> TO_THE_ASSISTANT = Texts.sections("conversacion").get("AL_ASISTENTE").stream()
            .map(Pattern::compile).toList();
    private static final Set<String> CHURCH = Set.copyOf(
            Words.terms(String.join(" ", Texts.sections("conversacion").get("IGLESIA"))));

    private Conversation() {
    }

    private static Map<Talk, List<Pattern>> rules() {
        final Map<String, List<String>> lines = Texts.sections("conversacion");
        final Map<Talk, List<Pattern>> rules = new EnumMap<>(Talk.class);
        for (final Talk talk : Talk.values()) {
            rules.put(talk, lines.get(talk.name()).stream().map(Pattern::compile).toList());
        }
        return rules;
    }

    static Heard listen(String written) {
        final StringBuilder rest = new StringBuilder();
        final List<Talk> talks = new ArrayList<>();
        final Matcher end = END.matcher(written);
        int start = 0;
        while (start < written.length()) {
            final boolean more = end.find();
            final int until = more ? end.start() : written.length();
            final int next = more ? end.end() : written.length();
            final Optional<Talk> talk = talkOf(written.substring(start, until));
            if (talk.isPresent()) {
                talks.add(talk.get());
            } else {
                rest.append(written, start, next);
            }
            start = next;
        }
        if (talks.isEmpty()) {
            return new Heard(null, written);
        }
        // What was asked weighs more than the courtesy around it.
        final Talk most = talks.stream().max(Comparator.comparing(Talk::weight)).orElseThrow();
        return new Heard(most, saysSomething(rest.toString())
                ? LEFT_OVER.matcher(rest).replaceFirst("") : "");
    }

    /** They speak to the assistant about itself: nothing of the church nor of Koinonía is named. */
    static boolean isAboutTheAssistant(String written) {
        final String plain = Words.plain(written);
        return TO_THE_ASSISTANT.stream().anyMatch(each -> each.matcher(plain).find())
                && Words.terms(written).stream().noneMatch(CHURCH::contains);
    }

    /** Only when nothing else is left in that part: "qué hora es" is also inside "a qué hora es el culto". */
    private static Optional<Talk> talkOf(String part) {
        final String plain = Words.plain(part);
        for (final String version : Stream.of(plain, Words.bare(plain)).distinct().toList()) {
            final String clean = NOT_LETTERS.matcher(version).replaceAll(" ").strip();
            for (final Map.Entry<Talk, List<Pattern>> rule : RULES.entrySet()) {
                for (final Pattern each : rule.getValue()) {
                    final Matcher found = each.matcher(clean);
                    if (found.find() && !saysSomething(found.replaceFirst(" "))) {
                        return Optional.of(rule.getKey());
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static boolean saysSomething(String text) {
        return NOT_LETTERS.splitAsStream(Words.plain(text))
                .anyMatch(each -> !FILLERS.contains(each) && !Words.terms(each).isEmpty());
    }

    /**
     * @param talk what it was; {@code null} when nothing was social
     * @param rest what is left to answer; empty when all of it was social
     */
    record Heard(Talk talk, String rest) {
    }
}
