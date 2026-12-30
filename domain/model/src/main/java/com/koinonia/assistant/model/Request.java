package com.koinonia.assistant.model;

import java.time.Instant;
import java.util.UUID;

/** A question that someone wanted a person of the church to answer. */
public record Request(UUID id, UUID accountId, String text, Status status, String answer, UUID answeredBy,
                      Instant createdAt, Instant answeredAt, int version) {
    private static final int MIN = 2;
    private static final int SHORTEST = 5;
    private static final int MAX = 1000;

    public static Request open(UUID id, UUID accountId, Question question, Instant now) {
        if (question.text().length() < SHORTEST) {
            throw AssistantException.invalid("Escribe tu pregunta completa para que una persona la entienda.");
        }
        return new Request(id, accountId, question.text(), Status.WAITING, null, null, now, null, 1);
    }

    public Request answer(String words, UUID by, int seen, Instant now) {
        if (seen != version || status != Status.WAITING) {
            throw AssistantException.changed();
        }
        final String clean = words == null ? "" : words.strip();
        if (clean.length() < MIN || clean.length() > MAX) {
            throw AssistantException.invalid("Escribe una respuesta de hasta " + MAX + " letras.");
        }
        return new Request(id, accountId, text, Status.ANSWERED, clean, by, createdAt, now, version + 1);
    }

    public enum Status {
        WAITING,
        ANSWERED
    }
}
