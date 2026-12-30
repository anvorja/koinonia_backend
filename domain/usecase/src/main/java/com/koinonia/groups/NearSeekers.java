package com.koinonia.groups;

import java.util.Set;
import java.util.UUID;

/** Implemented by whoever can measure: those who wait for a group and would reach that home. */
public interface NearSeekers {
    Set<UUID> of(UUID hostId, boolean stepFree);
}
