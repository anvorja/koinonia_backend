package com.koinonia.welcome.model;

import java.time.Instant;

/**
 * What the church says about one topic.
 *
 * @param body    empty when it says nothing
 * @param version nobody writes over what they did not read; 0 when nothing was ever written
 */
public record ChurchText(ChurchTopic topic, String body, int version, Instant changedAt) {
    static final int MAX = 3000;

    public static ChurchText none(ChurchTopic topic) {
        return new ChurchText(topic, "", 0, null);
    }

    public ChurchText changed(String text, Instant when) {
        final String clean = text == null ? "" : text.strip();
        if (clean.length() > MAX) {
            throw WelcomeException.invalid("Escribe máximo " + MAX + " letras.");
        }
        return new ChurchText(topic, clean, version + 1, when);
    }
}
