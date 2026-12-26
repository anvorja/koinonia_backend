package com.koinonia.nearby.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HomePointTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");
    private static final Place HOME = Place.home(3.3712, -76.5304);

    private final Random random = new Random(7);

    @Test
    void theShownPointIsNeverTheHomeAndGoesInAnyDirection() {
        final List<Place> points = new ArrayList<>();
        for (int each = 0; each < 2000; each++) {
            final Place shown = mark(HOME, null, List.of()).shown();
            assertThat(shown.distanceTo(HOME)).isBetween(HomePoint.SHIFT_MIN - 2, HomePoint.SHIFT_MAX + 2);
            points.add(shown);
        }
        assertThat(points).anyMatch(point -> point.latitude() > HOME.latitude() && point.longitude() > HOME.longitude())
                .anyMatch(point -> point.latitude() < HOME.latitude() && point.longitude() < HOME.longitude());
        assertThat(points.stream().mapToDouble(point -> Math.round(point.distanceTo(HOME))).distinct().count())
                .isGreaterThan(10);
    }

    @Test
    void itStaysUntilThePersonMoves() {
        final HomePoint first = mark(HOME, null, List.of());
        assertThat(mark(HOME.moved(10, 1), first, List.of())).isEqualTo(first);
        final HomePoint moved = mark(HOME.moved(400, 1), first, List.of());
        assertThat(moved.shown()).isNotEqualTo(first.shown());
        assertThat(moved.home().distanceTo(HOME)).isCloseTo(400, within(3.0));
    }

    /** Otherwise the average of the points of a building would be the building. */
    @Test
    void thoseOfTheSameBuildingShareThePointAndThoseNextDoorDoNot() {
        final HomePoint first = mark(HOME, null, List.of());
        assertThat(mark(HOME.moved(8, 2), null, List.of(first)).shown()).isEqualTo(first.shown());
        assertThat(mark(HOME.moved(25, 2), null, List.of(first)).shown()).isNotEqualTo(first.shown());
        final HomePoint tooNear = new HomePoint(UUID.randomUUID(), HOME.moved(10, 0), HOME.moved(1, 0), NOW);
        assertThat(mark(HOME, null, List.of(tooNear)).shown()).isNotEqualTo(tooNear.shown());
    }

    /** From the requirements: someone at 800 m is within 1 km and not within 500 m. */
    @Test
    void theMarginNeverChangesWhoIsWithinOneKilometer() {
        for (int each = 0; each < 500; each++) {
            final HomePoint other = mark(HOME.moved(800, random.nextDouble(6)), null, List.of());
            assertThat(Closeness.of(HOME.distanceTo(other.shown()))).isEqualTo(Closeness.ONE_KM);
            final HomePoint next = mark(HOME.moved(30, random.nextDouble(6)), null, List.of());
            assertThat(Closeness.of(HOME.distanceTo(next.shown()))).isEqualTo(Closeness.STEPS);
        }
        assertThat(Closeness.of(9000)).isEqualTo(Closeness.FIVE_KM);
    }

    @Test
    void measuresAndFramesDistances() {
        assertThat(HOME.distanceTo(new Place(HOME.latitude() + 0.01, HOME.longitude()))).isCloseTo(1112, within(1.0));
        final Place.Area area = HOME.around(500);
        for (int each = 0; each < 100; each++) {
            final Place edge = HOME.moved(500, random.nextDouble(6.28));
            assertThat(edge.latitude()).isBetween(area.south(), area.north());
            assertThat(edge.longitude()).isBetween(area.west(), area.east());
        }
    }

    @Test
    void onlyAcceptsPlacesOfTheRegionAndNeverWritesThemDown() {
        for (final double[] far : new double[][] {{40.4, -3.7}, {4.6, -74.1}, {Double.NaN, -76.5}, {3.4, 76.5}}) {
            assertThatThrownBy(() -> Place.home(far[0], far[1])).isInstanceOf(NearbyException.class);
        }
        assertThat(mark(HOME, null, List.of()).toString() + HOME.around(5)).doesNotContain("3.3", "76.5");
    }

    private HomePoint mark(Place home, HomePoint current, List<HomePoint> neighbours) {
        return HomePoint.mark(UUID.randomUUID(), home, current, neighbours, random, NOW);
    }
}
