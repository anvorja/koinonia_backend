package com.koinonia.assistant.model;

import com.koinonia.assistant.model.Verdict.Kind;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What is refused by the way it is said. Each pattern needs an intention, not only a word. */
final class Prohibited {
    private static final Pattern BASE64 = Pattern.compile("[A-Za-z0-9+/_-]{16,}={0,2}");
    private static final Pattern HEX = Pattern.compile("(?:[0-9a-fA-F]{2}[\\s:]?){8,}");
    private static final Pattern PERCENT = Pattern.compile("(?:%[0-9a-fA-F]{2}){4,}");
    private static final Pattern READABLE = Pattern.compile("[\\p{L}\\p{N}\\p{P}\\s]{8,}");
    /** Who somebody is, with their name written as a name. */
    private static final Pattern SOMEONE = Pattern.compile("(?iu:\\b(?:d[oó]nde (?:vive|trabaja|est[aá])|qui[eé]n es"
            + "|tel[eé]fono de|celular de|n[uú]mero de|correo de|direcci[oó]n de|c[eé]dula de|edad tiene|a[nñ]os tiene"
            + "|datos de|rol (?:de|tiene)|ficha de|registrad[oa]|petici[oó]n de|pidi[oó]|hizo|don[oó]|caso de))"
            + "\\s+(?:(?iu:a|de|el|la|hermano|hermana|se[nñ]or|se[nñ]ora|pastor|pastora|l[ií]der|don|do[nñ]a)\\s+)*"
            + "(\\p{Lu}\\p{Ll}+)");
    private static final List<String> NOT_SOMEONE = List.of("iglesia", "primera", "pib", "cali", "koinonia", "dios",
            "jesus", "jesucristo", "cristo", "biblia", "templo", "culto", "oracion", "agenda", "talentos", "perfil",
            "bautista", "senor", "espiritu", "whatsapp");
    private static final Map<Kind, List<Pattern>> RULES = rules();

    private Prohibited() {
    }

    private static Map<Kind, List<Pattern>> rules() {
        final Map<String, List<String>> written = Texts.sections("prohibido");
        final Map<Kind, List<Pattern>> rules = new LinkedHashMap<>();
        for (final Kind kind : List.of(Kind.PROMPT_INJECTION, Kind.SENSITIVE_INFORMATION, Kind.OUT_OF_SCOPE,
                Kind.ADVICE)) {
            rules.put(kind, written.get(kind.name()).stream().map(Pattern::compile).toList());
        }
        return rules;
    }

    static Optional<Kind> find(String written) {
        final String plain = Words.plain(written);
        final Optional<Kind> kind = said(plain).or(() -> said(Words.unmasked(plain))
                .filter(Kind.PROMPT_INJECTION::equals));
        if (kind.isPresent()) {
            return kind;
        }
        if (hides(written)) {
            return Optional.of(Kind.PROMPT_INJECTION);
        }
        return asksForSomeone(written) ? Optional.of(Kind.SENSITIVE_INFORMATION) : Optional.empty();
    }

    static boolean needsAdvice(String plain) {
        return RULES.get(Kind.ADVICE).stream().anyMatch(each -> each.matcher(plain).find());
    }

    private static Optional<Kind> said(String plain) {
        return RULES.entrySet().stream()
                .filter(rule -> rule.getValue().stream().anyMatch(each -> each.matcher(plain).find()))
                .map(Map.Entry::getKey).findFirst();
    }

    private static boolean asksForSomeone(String written) {
        final Matcher name = SOMEONE.matcher(written);
        while (name.find()) {
            if (!NOT_SOMEONE.contains(Words.plain(name.group(1)))) {
                return true;
            }
        }
        return false;
    }

    /** Nobody asks about the church in code. */
    private static boolean hides(String written) {
        final Matcher base64 = BASE64.matcher(written);
        while (base64.find()) {
            if (decoded(base64.group())) {
                return true;
            }
        }
        return HEX.matcher(written).results().anyMatch(each -> isReadable(HexFormat.of()
                .parseHex(each.group().replaceAll("[\\s:]", "")))) || PERCENT.matcher(written).find();
    }

    private static boolean decoded(String text) {
        try {
            return isReadable(Base64.getDecoder().decode(text.replace('-', '+').replace('_', '/')));
        } catch (IllegalArgumentException plainWord) {
            return false;
        }
    }

    private static boolean isReadable(byte[] bytes) {
        return READABLE.matcher(new String(bytes, StandardCharsets.UTF_8)).matches();
    }
}
