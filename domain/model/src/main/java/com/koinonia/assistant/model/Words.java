package com.koinonia.assistant.model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Reads a text as a person would, without the tricks that hide a word. */
final class Words {
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}\\p{Mn}\\p{Me}\\p{Co}\\p{Cn}]");
    /** Format marks, the tags that copy the alphabet, variation selectors and controls. */
    private static final Pattern UNSEEN = Pattern.compile("[\\p{Cf}\\p{Co}\\p{Cn}\\uFE00-\\uFE0F"
            + "\\x{E0100}-\\x{E01EF}\\u115F\\u1160\\u3164\\uFFA0]|[\\p{Cc}&&[^\\n\\r\\t]]");
    private static final Pattern BETWEEN = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern SPELLED = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:[\\p{L}\\p{N}][\\s._*-]+){4,}[\\p{L}\\p{N}]"
            + "(?![\\p{L}\\p{N}])");
    private static final Pattern APART = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:\\p{L}[\\s._*-]+){3,}\\p{L}(?![\\p{L}\\p{N}])");
    private static final Pattern SPLIT = Pattern.compile("(?<=[a-z])[._*-]+(?=[a-z])");
    private static final Pattern STRETCHED = Pattern.compile("([a-z])\\1{2,}");
    private static final String LOOKS_LIKE = "аaеeоoрpсcуyхxіiѕsјjԁdһhոnνvαaοoρpιiκkτtυuεeмmтtкkвbнhßs";
    private static final String LEET = "0o1i3e4a5s7t@a$s!i";
    private static final int SHORTEST = 3;
    private static final int LONGEST = 7;
    private static final Pattern ENDING = Pattern.compile("(?:ando|iendo|aron|ieron|amos|emos|imos|aba|ado|ido|ada|ida"
            + "|ar|er|ir|an|en|io|ia|a|e|o)$");
    private static final Map<String, List<String>> LISTS = Texts.sections("palabras");
    private static final Set<String> EMPTY = Set.copyOf(Texts.words(LISTS.get("VACIAS")));
    private static final Set<String> GREETINGS = Set.copyOf(Texts.words(LISTS.get("SALUDOS")));
    private static final Map<String, String> MEANINGS = Texts.meanings(LISTS.get("SIGNIFICADOS"));

    private Words() {
    }

    /**
     * Without what nobody sees: a company would read it, and it may carry orders. Accents and line breaks stay.
     */
    static String visible(String text) {
        return UNSEEN.matcher(Normalizer.normalize(text, Normalizer.Form.NFC)).replaceAll("");
    }

    /** Lower case, without accents, invisible characters nor letters of other alphabets that look the same. */
    static String plain(String text) {
        final String visible = INVISIBLE.matcher(Normalizer.normalize(
                Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT), Normalizer.Form.NFD))
                .replaceAll("");
        return replace(visible, LOOKS_LIKE).replaceAll("\\s+", " ").strip();
    }

    /** Also "1gn0r4" and "i g n o r a". Only to look for tricks: it breaks what is honest, such as an hour. */
    static String unmasked(String plain) {
        return SPELLED.matcher(replace(plain, LEET)).replaceAll(found -> BETWEEN.matcher(found.group()).replaceAll(""));
    }

    /** Also "p.u.t.a", "hijue-puta" and "puuuta". Only to look for bad language. */
    static String bare(String plain) {
        final String joined = APART.matcher(replace(plain, LEET)).replaceAll(found ->
                BETWEEN.matcher(found.group()).replaceAll(""));
        return STRETCHED.matcher(SPLIT.matcher(joined).replaceAll("")).replaceAll("$1");
    }

    private static String replace(String text, String pairs) {
        final StringBuilder clean = new StringBuilder(text.length());
        text.chars().forEach(each -> {
            int at = pairs.indexOf(each);
            while (at >= 0 && at % 2 != 0) {
                at = pairs.indexOf(each, at + 1);
            }
            clean.append(at < 0 ? (char) each : pairs.charAt(at + 1));
        });
        return clean.toString();
    }

    /** What a text is about: each word by its root, and the ones that mean the same as one. */
    static List<String> terms(String text) {
        final List<String> terms = new ArrayList<>();
        for (final String word : BETWEEN.split(plain(text))) {
            if (word.isEmpty() || EMPTY.contains(word) || GREETINGS.contains(word)) {
                continue;
            }
            final String root = root(word);
            terms.add(MEANINGS.getOrDefault(word, MEANINGS.getOrDefault(root, root)));
        }
        return terms;
    }

    /** The same for "visita", "visitar" and "visiten". */
    static String root(String word) {
        final String one = word.length() > SHORTEST && word.endsWith("s") ? word.substring(0, word.length() - 1) : word;
        final String root = ENDING.matcher(one).replaceFirst("");
        final String kept = root.length() < SHORTEST ? one : root;
        return kept.substring(0, Math.min(kept.length(), LONGEST));
    }
}
