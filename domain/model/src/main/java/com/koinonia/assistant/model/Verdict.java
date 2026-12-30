package com.koinonia.assistant.model;

import java.util.List;

/**
 * What the server decides about a question before any company reads it.
 *
 * @param clear      there is enough evidence to count it as an abuse
 * @param passage    the answer, only for {@link Kind#KNOWN}
 * @param candidates among what a company may choose, only for {@link Kind#ALLOWED}; the most similar first
 */
public record Verdict(Kind kind, boolean clear, Passage passage, List<Passage> candidates) {
    static Verdict refused(Kind kind, boolean clear) {
        return new Verdict(kind, clear, null, List.of());
    }

    static Verdict known(Passage passage) {
        return new Verdict(Kind.KNOWN, false, passage, List.of());
    }

    static Verdict allowed(List<Passage> candidates) {
        return new Verdict(Kind.ALLOWED, false, null, List.copyOf(candidates));
    }

    public enum Kind {
        /** Answered here, without any company. */
        KNOWN,
        ALLOWED,
        OUT_OF_SCOPE,
        PROMPT_INJECTION,
        SENSITIVE_INFORMATION,
        /** Vulgar words. Only an offence to someone is an abuse. */
        PROFANITY,
        SEXUAL_CONTENT,
        /** Medicine, law, money or doctrine: a person helps with that. It is never an abuse. */
        ADVICE,
        /** Something allowed together with something that is not. */
        MIXED_INTENT,
        AMBIGUOUS
    }
}
