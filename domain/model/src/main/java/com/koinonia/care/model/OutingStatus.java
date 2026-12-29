package com.koinonia.care.model;

public enum OutingStatus {
    /** The person has not said yes yet. */
    PROPOSED,
    ACCEPTED,
    DECLINED,
    DONE,
    CANCELLED;

    public boolean isOpen() {
        return this == PROPOSED || this == ACCEPTED;
    }
}
