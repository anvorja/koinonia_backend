package com.koinonia.assistant.model;

import java.time.Duration;

/** Each count starts with its first question. */
public enum Period {
    MINUTE(Duration.ofMinutes(1)),
    HOUR(Duration.ofHours(1)),
    DAY(Duration.ofDays(1)),
    /** Questions of a day that went to a company. */
    COMPANY_DAY(Duration.ofDays(1));

    private final Duration length;

    Period(Duration length) {
        this.length = length;
    }

    public Duration length() {
        return length;
    }
}
