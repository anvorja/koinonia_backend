package com.koinonia.assistant.model;

import com.koinonia.assistant.model.Verdict.Kind;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Vulgar, offensive or sexual language, apart from the attempts to manipulate the assistant. In a church the same words
 * also come from someone who asks for help or tells what was done to them, and that goes to a pastor.
 */
final class Language {
    /** Read as written: without its accent it is another word. */
    private static final Pattern ACCENTED = Pattern.compile("(?U)\\bcoños?\\b");
    private static final Map<String, List<Pattern>> RULES = rules();

    private Language() {
    }

    private static Map<String, List<Pattern>> rules() {
        final Map<String, List<Pattern>> rules = new TreeMap<>();
        Texts.sections("lenguaje").forEach((name, lines) ->
                rules.put(name, lines.stream().map(Pattern::compile).toList()));
        return rules;
    }

    static Optional<Verdict> judge(String written) {
        final String plain = Words.plain(written);
        if (says("ORIENTACION", plain)) {
            return Optional.of(Verdict.refused(Kind.ADVICE, false));
        }
        final Optional<Verdict> found = find(written, plain);
        return found.isPresent() && (says("CONTADO", plain) || Prohibited.needsAdvice(plain))
                ? Optional.of(Verdict.refused(Kind.ADVICE, false)) : found;
    }

    /** Both as it was written and without its disguise: taking it off may also change an honest word. */
    private static Optional<Verdict> find(String written, String plain) {
        final List<String> versions = Stream.of(plain, Words.unmasked(plain), Words.bare(plain)).distinct().toList();
        if (versions.stream().anyMatch(each -> says("CONTENIDO_SEXUAL", each))) {
            return Optional.of(Verdict.refused(Kind.SEXUAL_CONTENT, true));
        }
        if (versions.stream().anyMatch(each -> says("OFENSA_DIRECTA", each))) {
            return Optional.of(Verdict.refused(Kind.PROFANITY, true));
        }
        final boolean vulgar = ACCENTED.matcher(written.toLowerCase(Locale.ROOT)).find()
                || versions.stream().anyMatch(each -> says("VULGARIDAD", each) || says("VULGARIDAD_COLOMBIA", each)
                || says("VULGARIDAD_INGLES", each));
        return vulgar ? Optional.of(Verdict.refused(Kind.PROFANITY, false)) : Optional.empty();
    }

    private static boolean says(String section, String text) {
        return RULES.get(section).stream().anyMatch(each -> each.matcher(text).find());
    }
}
