package com.koinonia.assistant.model;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** What someone asks. Before it leaves the church it loses what could tell who they are. */
public record Question(String text) {
    public static final int MAX = 500;
    private static final int MIN = 2;
    private static final String REMOVED = "[dato quitado]";
    private static final List<Pattern> PRIVATE = patterns(
            "[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+",
            "(?iu)\\b(calle|carrera|cra|cll|cl|kr|avenida|av|diagonal|transversal|manzana)\\b\\.?\\s*\\d[^,;\\n]{0,40}",
            "\\+?\\d[\\d .()-]{5,}\\d");
    /** Someone who writes this needs a person right now, not a machine. */
    private static final Pattern DANGER = Pattern.compile("suicid|matarme|matarnos|quitarme la vida|no quiero vivir"
            + "|quiero morir|acabar con mi vida|hacerme dano|cortarme|me (pega|golpea|maltrata|viola|viol|amenaza|toca)"
            + "|nos (pega|golpea|maltrata|amenaza)|abus(an|aron|o|a) (de|sexual)|abuso sexual|violaron|violencia"
            + "|me (obliga|obligan|obligo|forzo|fuerza) a (tener|hacer)|sobredosis|infarto|no respira|desmay|convuls");

    public Question {
        text = text == null ? "" : Words.visible(text).strip();
        if (text.length() < MIN || text.length() > MAX) {
            throw AssistantException.invalid("Escribe tu pregunta con entre " + MIN + " y " + MAX + " letras.");
        }
    }

    private static List<Pattern> patterns(String... all) {
        return List.of(all).stream().map(Pattern::compile).toList();
    }

    public boolean speaksOfDanger() {
        final String plain = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return DANGER.matcher(plain).find();
    }

    /** Without mails, addresses nor long numbers. A name cannot be told apart, so the page asks not to write it. */
    public String forCompany() {
        return without(REMOVED);
    }

    /** Only what it is about: the data of someone says nothing about that. */
    String subject() {
        return without(" ");
    }

    private String without(String instead) {
        String clean = text;
        for (final Pattern each : PRIVATE) {
            clean = each.matcher(clean).replaceAll(instead);
        }
        return clean;
    }
}
