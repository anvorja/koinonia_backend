package com.koinonia.sharing.model;

/** What the church receives in quantity. */
public enum Category {
    CLOTHES(false),
    FOOD(true),
    DRINKS(true),
    HYGIENE(false),
    DIAPERS(false),
    BEDDING(false),
    MEDICINES(true),
    /** Gauze, plasters and the like. */
    FIRST_AID(false),
    OTHER(false);

    private final boolean expires;

    Category(boolean expires) {
        this.expires = expires;
    }

    /** Without the date of its package it is not received. */
    public boolean needsDate() {
        return expires;
    }
}
