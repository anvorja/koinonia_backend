package com.koinonia.assistant.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Questions that the church expects, each with its own answer or with the approved text that has it. */
final class Bank {
    private static final String QUESTION = "- ";
    private static final String TEXT = "= ";
    private static final String GREETING = "Saludo";
    private static final String THANKS = "Gracias";
    private static final String HYMNAL = "Himnario";
    private static final String NETWORKS = "Redes de la iglesia";
    private static final String NO_FILES = "Archivos por el chat";

    private final List<Passage> own;
    private final Map<String, List<String>> elsewhere;

    private Bank(List<Passage> own, Map<String, List<String>> elsewhere) {
        this.own = own;
        this.elsewhere = elsewhere;
    }

    static Bank load() {
        final List<Passage> own = new ArrayList<>();
        final Map<String, List<String>> elsewhere = new HashMap<>();
        Texts.sections("banco").forEach((title, lines) -> {
            final List<String> questions = with(lines, QUESTION);
            final List<String> text = with(lines, TEXT);
            if (text.isEmpty()) {
                elsewhere.put(title, questions);
            } else {
                own.add(new Passage(Passage.idOf("Banco", "La iglesia", title), title, null,
                        String.join("\n", text), questions));
            }
        });
        return new Bank(List.copyOf(own), Map.copyOf(elsewhere));
    }

    private static List<String> with(List<String> lines, String mark) {
        return lines.stream().filter(line -> line.startsWith(mark)).map(line -> line.substring(mark.length()))
                .toList();
    }

    /** What is not among the texts of a person is not offered to them, although the bank knows about it. */
    List<Passage> complete(List<Passage> texts) {
        final List<Passage> all = new ArrayList<>(own);
        texts.forEach(each -> all.add(each.with(elsewhere.getOrDefault(each.id(), each.examples()))));
        return all;
    }

    Optional<Passage> greeting(String written, List<Passage> all) {
        final String title = Words.plain(written).contains("graci") || Words.plain(written).contains("bendi")
                || Words.plain(written).contains("adios") ? THANKS : GREETING;
        return all.stream().filter(each -> title.equals(each.title())).findFirst();
    }

    Passage hymnal() {
        return titled(HYMNAL);
    }

    Passage networks() {
        return titled(NETWORKS);
    }

    Passage noFiles() {
        return titled(NO_FILES);
    }

    private Passage titled(String title) {
        return own.stream().filter(each -> title.equals(each.title())).findFirst().orElseThrow();
    }

    List<String> examples() {
        final List<String> all = new ArrayList<>();
        own.forEach(each -> all.addAll(each.examples()));
        elsewhere.values().forEach(all::addAll);
        return all;
    }

    Set<String> places() {
        return elsewhere.keySet();
    }
}
