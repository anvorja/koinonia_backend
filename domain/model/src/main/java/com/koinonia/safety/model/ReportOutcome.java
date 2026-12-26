package com.koinonia.safety.model;

/** How the team ended a report. The person who sent it reads the answer, never the measures. */
public enum ReportOutcome {
    MEASURES,
    NO_MEASURES,
    NOT_ENOUGH,
    REFERRED
}
