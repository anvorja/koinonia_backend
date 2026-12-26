package com.koinonia.access.model;

import java.util.List;
import java.util.Set;

/**
 * A part of the user manual.
 *
 * @param readers roles it is written for; empty when it is for everyone
 */
public record ManualChapter(String title, Set<Role> readers, List<Topic> topics) {

    public ManualChapter {
        readers = Set.copyOf(readers);
        topics = List.copyOf(topics);
    }

    /** The super administrator has no limits in the application, so neither has their manual. */
    public boolean isFor(Set<Role> roles) {
        return readers.isEmpty() || roles.contains(Role.SUPER_ADMIN) || roles.stream().anyMatch(readers::contains);
    }

    public record Topic(String title, String text) {
    }
}
