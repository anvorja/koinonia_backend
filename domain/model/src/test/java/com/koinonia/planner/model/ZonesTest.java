package com.koinonia.planner.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ZonesTest {
    private static final double GAP = 1500;
    private final Random random = new Random(3);

    @Test
    void itFindsThePlacesWithoutBeingToldHowManyThereAre() {
        final List<Seeker> north = around(0, 6000, 300, 9);
        final List<Seeker> south = around(0, 0, 300, 14);
        final List<Seeker> alone = List.of(at(9000, 9000), at(-7000, 3000));
        final List<Seeker> all = new ArrayList<>(north);
        all.addAll(alone);
        all.addAll(south);
        final List<List<Seeker>> zones = Zones.of(all, 5, GAP);
        assertThat(zones).hasSize(2);
        assertThat(zones.getFirst()).containsExactlyInAnyOrderElementsOf(south);
        assertThat(zones.getLast()).containsExactlyInAnyOrderElementsOf(north);
    }

    @Test
    void twoCrowdedPlacesThatAreCloseAreStillTwo() {
        final List<Seeker> all = new ArrayList<>(around(0, 0, 100, 10));
        all.addAll(around(1100, 0, 100, 10));
        assertThat(Zones.of(all, 5, GAP)).hasSize(2);
        assertThat(Zones.of(around(0, 0, 100, 12), 5, GAP)).hasSize(1);
    }

    @Test
    void fewOrFarPeopleAreNoZone() {
        assertThat(Zones.of(around(0, 0, 10, 4), 5, GAP)).isEmpty();
        assertThat(Zones.of(IntStream.range(0, 8).mapToObj(i -> at(i * 4000, 0)).toList(), 5, GAP)).isEmpty();
        final Seeker same = at(0, 0);
        assertThat(Zones.of(IntStream.range(0, 6).mapToObj(i -> same).toList(), 5, GAP)).hasSize(1);
    }

    @Test
    void theMiddleIsCloserToEveryoneTogetherAndToWhoFindsItHarder() {
        final List<Seeker> people = List.of(at(0, 0), at(100, 0), at(0, 100), at(5000, 0));
        final Spot middle = Zones.middle(people);
        final Spot mean = PlannerTest.spot(1275, 25);
        assertThat(total(people, middle)).isLessThan(total(people, mean));
        final Seeker frail = new Seeker(UUID.randomUUID(), PlannerTest.spot(1000, 0), true, true);
        final Spot pulled = Zones.middle(List.of(at(0, 0), at(0, 10), frail));
        assertThat(pulled.to(frail.spot())).isLessThan(100);
        assertThat(Zones.middle(List.of(at(0, 0))).to(PlannerTest.spot(0, 0))).isLessThan(1);
    }

    private static double total(List<Seeker> people, Spot spot) {
        return people.stream().mapToDouble(each -> each.spot().to(spot)).sum();
    }

    private List<Seeker> around(int east, int north, int spread, int people) {
        return IntStream.range(0, people).mapToObj(i -> at(east + random.nextInt(2 * spread) - spread,
                north + random.nextInt(2 * spread) - spread)).toList();
    }

    private static Seeker at(int east, int north) {
        return new Seeker(UUID.randomUUID(), PlannerTest.spot(east, north), false, false);
    }
}
