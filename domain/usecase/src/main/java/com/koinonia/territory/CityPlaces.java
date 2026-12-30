package com.koinonia.territory;

import com.koinonia.nearby.HomePlaces;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Public API of the territory module, for who plans over the map. Never show nor keep what it gives about people. */
public interface CityPlaces {
    /** The home that each one marked or, without it, the middle of the neighbourhood that they wrote. */
    Map<UUID, HomePlaces.Point> of(Collection<UUID> accounts);

    /** Empty outside the city. */
    Optional<String> nameAt(double latitude, double longitude);

    /** The official name. Empty when it is not one of the city. */
    Optional<String> named(String written);
}
