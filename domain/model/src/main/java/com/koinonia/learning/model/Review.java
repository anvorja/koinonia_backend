package com.koinonia.learning.model;

/** What the office said of something that a person wants to teach. */
public enum Review {
    WAITING,
    PUBLISHED,
    REJECTED,
    /** Whoever teaches it, or the office, took it back. */
    CANCELLED
}
