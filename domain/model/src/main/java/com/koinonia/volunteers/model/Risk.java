package com.koinonia.volunteers.model;

/** What a mistake could cost to someone else. Being a member or baptized never opens the ones that need clearance. */
public enum Risk {
    NONE,
    MINORS,
    VULNERABLE,
    MONEY,
    /** Taking people in a car. */
    DRIVING,
    /** Someone of the health field, who checks the medicines that people give. */
    MEDICINES;

    public boolean needsClearance() {
        return this != NONE;
    }
}
