package com.koinonia.assistant.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The real manual, as anyone in the church reads it. */
final class Manual {
    private Manual() {
    }

    static List<Passage> everyone() {
        final List<Passage> all = new ArrayList<>();
        for (final String chapter : read().split("(?m)^# ")) {
            final String[] parts = chapter.split("(?m)^## ");
            if (!parts[0].contains("| EVERYONE")) {
                continue;
            }
            final String title = parts[0].substring(0, parts[0].indexOf(" |"));
            for (int each = 1; each < parts.length; each++) {
                final String[] topic = parts[each].split("\n", 2);
                all.add(Passage.of("Manual", title, topic[0].strip(), "Manual: " + title, topic[1].strip()));
            }
        }
        all.add(Passage.of("Agenda", "La iglesia", "Próximos encuentros", "Agenda",
                "Vigilia. sábado 2 de enero de 2027, 7:00 p. m. Templo"));
        for (final String title : List.of("Misión y visión", "Historia de la iglesia", "Años de la iglesia",
                "Ministerios de la iglesia",
                "Transmisión del culto", "Horario de la secretaría")) {
            all.add(Passage.of("Iglesia", "La iglesia", title, "Primeros Pasos", "Lo que escribió la oficina."));
        }
        return all;
    }

    private static String read() {
        try (InputStream file = Manual.class.getResourceAsStream("/manual/manual.txt")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
