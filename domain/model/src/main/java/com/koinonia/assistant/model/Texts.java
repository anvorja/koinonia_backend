package com.koinonia.assistant.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Texts that travel with the code, so each version answers with what was tried for it. */
final class Texts {
    private static final String TITLE = "# ";

    private Texts() {
    }

    static String read(String name) {
        try (InputStream file = Texts.class.getResourceAsStream("/assistant/" + name + ".txt")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    /** The lines below each title. */
    static Map<String, List<String>> sections(String name) {
        final Map<String, List<String>> sections = new LinkedHashMap<>();
        List<String> current = new ArrayList<>();
        for (final String line : read(name).split("\n")) {
            if (line.startsWith(TITLE)) {
                current = new ArrayList<>();
                sections.put(line.substring(TITLE.length()).strip(), current);
            } else if (!line.isBlank()) {
                current.add(line.strip());
            }
        }
        return sections;
    }

    static List<String> words(List<String> lines) {
        return List.of(String.join(" ", lines).split("\\s+"));
    }

    /** Each line starts with the word that stands for the others. */
    static Map<String, String> meanings(List<String> lines) {
        final Map<String, String> meanings = new HashMap<>();
        for (final String line : lines) {
            final String[] same = line.split("\\s+");
            for (final String each : same) {
                meanings.put(each, same[0]);
                meanings.put(Words.root(each), same[0]);
            }
        }
        return meanings;
    }
}
