package com.koinonia.nearby.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Where someone lives and the point that stands for it on the map, some 40 meters away.
 *
 * <p>Whatever others get is calculated from {@code shown}, never from {@code home}: repeating a search, or doing it
 * from many places, only finds {@code shown} again. For the same reason it does not change by itself, and those who
 * live in the same building share it: with one for each person, their average would be the building.
 */
public record HomePoint(UUID accountId, Place home, Place shown, Instant movedAt) {
    /** People of the same building do not mark exactly the same point. */
    public static final double SAME_BUILDING = 15;
    static final double SHIFT_MIN = 30;
    static final double SHIFT_MAX = 50;

    /**
     * @param current    what this person had; {@code null} the first time
     * @param neighbours others who live within {@link #SAME_BUILDING}
     */
    public static HomePoint mark(UUID accountId, Place home, HomePoint current, List<HomePoint> neighbours,
                                 RandomGenerator random, Instant when) {
        if (current != null && current.home.distanceTo(home) <= SAME_BUILDING) {
            return current;
        }
        final Place shown = neighbours.stream().filter(each -> each.home.distanceTo(home) <= SAME_BUILDING)
                .map(HomePoint::shown).filter(point -> hides(point, home)).findFirst()
                .orElseGet(() -> home.moved(random.nextDouble(SHIFT_MIN, SHIFT_MAX),
                        random.nextDouble(2 * Math.PI)));
        return new HomePoint(accountId, home, shown, when);
    }

    private static boolean hides(Place shown, Place home) {
        final double distance = shown.distanceTo(home);
        return distance >= SHIFT_MIN - SAME_BUILDING && distance <= SHIFT_MAX + SAME_BUILDING;
    }
}
