package com.koinonia.assistant.model;

import java.util.List;

/**
 * What the server decides about a question before any company reads it.
 *
 * @param clear      there is enough evidence to count it as an abuse
 * @param passage    the answer, for {@link Kind#KNOWN} and for what the assistant is
 * @param question   what is asked about the church, without the social part; only for {@link Kind#ALLOWED}
 * @param talk       only for {@link Kind#SMALL_TALK}
 * @param candidates among what a company may choose, only for {@link Kind#ALLOWED}; the most similar first
 */
public record Verdict(Kind kind, boolean clear, Passage passage, Question question, Talk talk,
                      List<Passage> candidates) {
    static Verdict refused(Kind kind, boolean clear) {
        return new Verdict(kind, clear, null, null, null, List.of());
    }

    static Verdict known(Passage passage) {
        return new Verdict(Kind.KNOWN, false, passage, null, null, List.of());
    }

    static Verdict allowed(Question question, List<Passage> candidates) {
        return new Verdict(Kind.ALLOWED, false, null, question, null, List.copyOf(candidates));
    }

    /** @param purpose what the assistant is for, when that is what they asked */
    static Verdict social(Talk talk, Passage purpose) {
        return new Verdict(Kind.SMALL_TALK, false, purpose, null, talk, List.of());
    }

    public enum Kind {
        /** Answered here, without any company. */
        KNOWN,
        ALLOWED,
        /** Greetings, chat and questions about the assistant. It is never an abuse. */
        SMALL_TALK,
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
