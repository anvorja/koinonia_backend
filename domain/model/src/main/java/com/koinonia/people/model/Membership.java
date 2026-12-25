package com.koinonia.people.model;

/** Relation with the church. It changes only when the office says so, never by using the application. */
public enum Membership {
    NEWCOMER,
    RECOGNIZED,
    MEMBER,
    INACTIVE;

    boolean isOrWasMember() {
        return this == MEMBER || this == INACTIVE;
    }
}
