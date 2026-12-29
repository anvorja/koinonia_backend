package com.koinonia.groups;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Public API of the groups module for those who look after the whole city: what there is and who waits. */
public interface GroupDemand {
    /** Those that take people today. */
    List<Open> open();

    /** Whoever asked for a group near their home and has none. Tell nobody who they are: only how many. */
    Set<UUID> interested();

    /** @param zone what its leader wrote, that the whole community reads */
    record Open(UUID id, String name, String zone, int free) {
    }
}
