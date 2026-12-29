package com.koinonia.people;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Public API of the people module: the neighbourhood that each one wrote, only to count them by area. */
public interface Neighborhoods {
    /** Who wrote none is not in the map. */
    Map<UUID, String> of(Collection<UUID> accountIds);
}
