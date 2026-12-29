package com.koinonia.nearby.model.gateways;

import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.Place;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomePointRepository {
    Optional<HomePoint> find(UUID accountId);

    List<HomePoint> findAll(Collection<UUID> accountIds);

    /** Those who live there, whether they show it or not. */
    List<HomePoint> findLivingIn(Place.Area area);

    /** Those whose point on the map is there, whether they show it or not. */
    List<HomePoint> findShownIn(Place.Area area);

    /** All of them, whether they show it or not. */
    List<HomePoint> findAll(int limit);

    void save(HomePoint point);

    void delete(UUID accountId);
}
