package com.koinonia.access;

import java.util.Map;
import java.util.UUID;

/** Public API of the access module: the sectors of the church, and who looks after each part of the city. */
public interface Sectors {
    /** The caller, only if they look after the coverage. Fails otherwise. */
    Viewer viewer(String subject);

    /** The caller, only if they say which areas each sector has. Fails otherwise. */
    Identity organizer(String subject);

    /** Fails unless the caller may see how many people live in each part of the city. */
    void checkDistributionViewer(String subject);

    /** Name of every open sector. */
    Map<UUID, String> all();

    /**
     * @param wholeCity sees everything, whatever sectors they have
     * @param sectors   open ones that they coordinate, with their names
     */
    record Viewer(UUID id, boolean wholeCity, Map<UUID, String> sectors) {
    }
}
