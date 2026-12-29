package com.koinonia.nearby;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Public API of the nearby module: where these people live, only to count them by area. Never keep it, nor show it or
 * write it anywhere.
 */
public interface HomePlaces {
    /** Who did not mark their home is not in the map. */
    Map<UUID, Point> of(Collection<UUID> accountIds);

    record Point(double latitude, double longitude) {
        @Override
        public String toString() {
            return "Point[hidden]";
        }
    }
}
