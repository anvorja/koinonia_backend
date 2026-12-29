package com.koinonia.volunteers.model;

/** What a mistake could cost to someone else. Being a member or baptized never opens the ones that need clearance. */
public enum Risk {
    NONE,
    MINORS,
    VULNERABLE,
    MONEY;

    public boolean needsClearance() {
        return this != NONE;
    }
}
