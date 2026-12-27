package com.koinonia.prayer.model;

/** Who reads a request. Only the author chooses it. */
public enum Audience {
    ONLY_ME,
    PASTORS,
    /** Those of one group, without a review unless someone asks for it. */
    GROUP,
    /** After a pastor reviews it. */
    COMMUNITY
}
