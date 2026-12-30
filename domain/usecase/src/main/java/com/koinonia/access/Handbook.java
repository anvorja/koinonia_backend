package com.koinonia.access;

import java.util.List;

/** Public API of the access module: what the manual says to each person. */
public interface Handbook {
    /** The chapters for the roles of the caller, and no other. */
    List<Chapter> read(String subject);

    record Chapter(String title, List<Topic> topics) {
    }

    record Topic(String title, String text) {
    }
}
