package com.koinonia.safety.model;

public enum ReportCategory {
    HARASSMENT,
    VIOLENCE,
    MINOR_AT_RISK,
    FRAUD,
    IMPERSONATION,
    CONTENT,
    OTHER;

    /** Someone may be in danger now, so it goes before everything else. */
    public boolean isUrgent() {
        return this == VIOLENCE || this == MINOR_AT_RISK;
    }
}
