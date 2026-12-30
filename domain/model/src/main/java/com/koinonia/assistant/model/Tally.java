package com.koinonia.assistant.model;

/** What is counted each day. Never who asked nor what they wrote. */
public enum Tally {
    ASKED,
    /** While the assistant was paused for that person. */
    BLOCKED,
    LIMITED,
    /** Answered here, without a company. */
    KNOWN,
    /** A company had already chosen the answer of the same question. */
    REMEMBERED,
    /** Greetings and chat, answered here with a fixed text. */
    SMALL_TALK,
    OUT_OF_SCOPE,
    PROMPT_INJECTION,
    SENSITIVE_INFORMATION,
    MIXED_INTENT,
    PROFANITY,
    SEXUAL_CONTENT,
    ADVICE,
    AMBIGUOUS,
    COMPANY,
    COMPANY_FAILED,
    /** The company found nothing, or said that it was about something else. */
    COMPANY_NONE,
    /** Neither the money nor the company were available. */
    POSTPONED,
    PAUSED,
    /** Thousandths of a second that the companies took, all together. */
    COMPANY_TIME
}
