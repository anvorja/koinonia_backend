package com.koinonia.family;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Public API of the family module: who lives with whom, only so nobody plans to take them to different places. */
public interface Households {
    /** The home of each one, without those who are in none. */
    Map<UUID, UUID> of(Collection<UUID> accounts);
}
