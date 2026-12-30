package com.koinonia.planner.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

class StreetMapTest {
    private static final StreetMap STREETS = new StreetMap();
    private static final Spot TEMPLE = new Spot(3.4545, -76.5262);
    private static final Spot STADIUM = new Spot(3.4297, -76.5413);
    private static final Spot HILL = new Spot(3.4358, -76.5648);
    private static final double EVERYWHERE = 20_000;

    @Test
    void theWayGoesAroundWhatALineCrosses() {
        final double way = STREETS.to(HILL, EVERYWHERE).applyAsDouble(STADIUM);
        assertThat(STADIUM.to(HILL)).isBetween(2500.0, 2900.0);
        assertThat(way).isBetween(5000.0, 6500.0);
        assertThat(STREETS.to(STADIUM, EVERYWHERE).applyAsDouble(HILL)).isCloseTo(way, within(1.0));
    }

    @Test
    void noWayIsShorterThanALine() {
        final ToDoubleFunction<Spot> temple = STREETS.to(TEMPLE, EVERYWHERE);
        for (final Spot from : List.of(STADIUM, HILL, new Spot(3.3753, -76.5328), new Spot(3.4656, -76.5217))) {
            // Each street is written in whole meters.
            assertThat(temple.applyAsDouble(from)).isBetween(from.to(TEMPLE) * 0.99, from.to(TEMPLE) * 3);
        }
    }

    @Test
    void neighboursAreNextToEachOther() {
        final Spot next = new Spot(3.45452, -76.52622);
        assertThat(STREETS.to(TEMPLE, 1000).applyAsDouble(next)).isLessThan(10);
        assertThat(STREETS.to(TEMPLE, 1000).applyAsDouble(TEMPLE)).isZero();
    }

    @Test
    void nobodyGoesBeyondTheFarthest() {
        assertThat(STREETS.to(TEMPLE, 1000).applyAsDouble(STADIUM)).isInfinite();
    }

    @Test
    void outsideTheMapItIsALineAndABit() {
        final Spot town = new Spot(3.2400, -76.5390);
        final double line = town.to(STADIUM) * StreetMap.DETOUR;
        assertThat(STREETS.to(town, EVERYWHERE).applyAsDouble(STADIUM)).isEqualTo(line);
        assertThat(STREETS.to(STADIUM, EVERYWHERE).applyAsDouble(town)).isEqualTo(line);
        assertThat(Streets.STRAIGHT.to(town, 1).applyAsDouble(STADIUM)).isEqualTo(STADIUM.to(town));
    }
}
