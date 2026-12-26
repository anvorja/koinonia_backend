package com.koinonia.nearby.model.gateways;

import com.koinonia.nearby.model.HomePoint;
import com.koinonia.nearby.model.Place;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HomePointRepository {
    Optional<HomePoint> find(UUID accountId);

    /** Those who live there, whether they show it or not. */
    List<HomePoint> findLivingIn(Place.Area area);

    /** Those whose point on the map is there, whether they show it or not. */
    List<HomePoint> findShownIn(Place.Area area);

    void save(HomePoint point);

    void delete(UUID accountId);
}
