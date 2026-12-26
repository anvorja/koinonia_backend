package com.koinonia.prayer.model;

/** Who reads a request. Only the author chooses it. */
public enum Audience {
    ONLY_ME,
    PASTORS,
    /** After a pastor reviews it. */
    COMMUNITY
}
