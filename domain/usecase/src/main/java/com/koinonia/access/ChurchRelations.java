package com.koinonia.access;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * What the access module asks for: the relation of each person with the church, as the office confirmed it. It is never
 * a role and allows nothing.
 */
public interface ChurchRelations {
    /** An account that is not in the map has nothing confirmed yet. */
    Map<UUID, String> of(Collection<UUID> accountIds);
}
