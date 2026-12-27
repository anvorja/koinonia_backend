package com.koinonia.prayer.model;

public enum PrayerStatus {
    /** The author keeps it, or it waits for a pastor to read it. */
    OPEN,
    /** A pastor read it. */
    RECEIVED,
    /** Waits for a pastor before the community sees it. */
    IN_REVIEW,
    /** The author has to change something. */
    RETURNED,
    /** The community sees it until its week ends. */
    PUBLISHED,
    ENDED
}
