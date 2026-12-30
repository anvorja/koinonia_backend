package com.koinonia.welcome.model;

/** What the church says about itself, in the order in which it is read. */
public enum ChurchTopic {
    MISSION("Misión"),
    VISION("Visión"),
    HISTORY("Historia"),
    MINISTRIES("Ministerios"),
    LIVE("Culto en vivo");

    private final String title;

    ChurchTopic(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
