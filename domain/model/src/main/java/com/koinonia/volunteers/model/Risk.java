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
    MEDICINES,
    /** The inventory of what people give. */
    STORE,
    /** Starting and leading the answer of the church to an emergency. */
    EMERGENCY,
    /** Going to help someone in an emergency. */
    RESCUE;

    public boolean needsClearance() {
        return this != NONE;
    }
}
