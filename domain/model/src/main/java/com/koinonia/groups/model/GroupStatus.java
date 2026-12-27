package com.koinonia.groups.model;

public enum GroupStatus {
    /** Waits for the pastor. */
    PROPOSED,
    /** The pastor asked for a change. */
    RETURNED,
    REJECTED,
    /** The church answers for it, and the community may find it. */
    OFFICIAL
}
