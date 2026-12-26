package com.koinonia.visits.model;

public enum VisitStatus {
    /** Waiting for someone to go. */
    REQUESTED,
    ASSIGNED,
    DONE,
    CANCELLED;

    public boolean isOpen() {
        return this == REQUESTED || this == ASSIGNED;
    }
}
