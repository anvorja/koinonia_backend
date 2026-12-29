package com.koinonia.assistant.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Texts that travel with the code, so each version answers with what was tried for it. */
public record Rules(String rules, String church) {
    public static Rules load() {
        return new Rules(read("reglas"), read("iglesia"));
    }

    private static String read(String name) {
        try (InputStream file = Rules.class.getResourceAsStream("/assistant/" + name + ".txt")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
