package com.koinonia.groups;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Implemented by whoever knows the city: the neighborhood of each person, never their address nor their point. */
public interface HomeAreas {
    /** Without those whose neighborhood is not known. */
    Map<UUID, String> named(Collection<UUID> accounts);
}
