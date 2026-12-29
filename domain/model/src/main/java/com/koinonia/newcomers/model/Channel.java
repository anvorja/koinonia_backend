package com.koinonia.newcomers.model;

/** How someone new wants the church to reach them. */
public enum Channel {
    WHATSAPP,
    CALL,
    /** At the church, on the day they come. */
    IN_PERSON;

    public boolean needsPhone() {
        return this != IN_PERSON;
    }
}
