package com.koinonia.planner.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PlannerTest {
    private static final double LATITUDE = 3.40;
    private static final double LONGITUDE = -76.53;
    /** Degrees of one meter, near enough. */
    private static final double METER = 1 / 111_195.0;
    private static final PlannerSettings SETTINGS = new PlannerSettings(3000, 1000, 5, 8, 12, 1, 1);
    private static final PlannerSettings SMALL = new PlannerSettings(3000, 1000, 2, 3, 5, 1, 1);

    private final Random random = new Random(7);

    @Test
    void whoNeverOfferedIsNotAChoiceAndTheClosestOfTheOthersIs() {
        final List<Party> people = around(0, 0, 200, 8);
        final Venue close = home(150, 0, 10);
        final Venue far = home(900, 0, 14);
        final Planner planner = new Planner(people, List.of(far, close), SETTINGS, Preference.CLOSE, Streets.STRAIGHT);
        final Plan plan = planner.spread();
        assertThat(plan.opened()).containsExactly(close.id());
        assertThat(plan.pending()).isZero();
        assertThat(plan.seated()).isEqualTo(8);
        assertThat(plan.people(far)).isZero();
        assertThat(plan.average(close)).isBetween(10.0, 500.0).isLessThanOrEqualTo(plan.farthest(close));
        assertThat(plan.average()).isEqualTo(plan.average(close));
        assertThat(planner.with(far).people(far)).isEqualTo(8);
        assertThat(plan.beyond(close, 500)).isZero();
        assertThat(plan.beyond(close, 0)).isEqualTo(8);
        assertThat(planner.with(far).isBetterThan(plan)).isFalse();
    }

    @Test
    void whatSomeoneCannotDoIsNeverMadeUpFor() {
        final List<Party> people = new ArrayList<>(around(0, 0, 100, 6));
        final Party needsNear = one(0, 1500, true, false);
        final Party needsNoStairs = one(0, 0, false, true);
        final Party tooFar = one(0, 9000, false, false);
        people.addAll(List.of(needsNear, needsNoStairs, tooFar));
        final Plan plan = new Planner(people, List.of(home(0, 0, 12)), SETTINGS, Preference.CLOSE,
                Streets.STRAIGHT).spread();
        assertThat(plan.left()).containsExactlyInAnyOrder(needsNear, needsNoStairs, tooFar);
        final Venue flat = new Venue(UUID.randomUUID(), spot(0, 0), 12, true, false, 0);
        assertThat(new Planner(people, List.of(flat), SETTINGS, Preference.CLOSE, Streets.STRAIGHT).spread().left())
                .containsExactlyInAnyOrder(needsNear, tooFar);
    }

    @Test
    void thoseWhoLiveTogetherGoTogetherAndNobodySitsWithoutAChair() {
        final Seeker mother = seeker(0, 0);
        final Party family = new Party(List.of(mother, seeker(0, 0), seeker(0, 0)));
        final List<Party> people = new ArrayList<>(around(0, 0, 300, 8));
        people.add(family);
        final Venue one = home(0, 0, 6);
        final Venue other = home(400, 0, 6);
        final Plan plan = new Planner(people, List.of(one, other), SETTINGS, Preference.CLOSE,
                Streets.STRAIGHT).spread();
        assertThat(plan.pending()).isZero();
        assertThat(plan.seats().values()).anyMatch(each -> each.contains(family));
        assertThat(plan.people(one)).isLessThanOrEqualTo(6);
        assertThat(plan.people(other)).isLessThanOrEqualTo(6);
        assertThatThrownBy(() -> new Party(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aGroupThatGoesOnTakesEvenOnePersonAndANewOneNeedsEnough() {
        final Venue going = new Venue(UUID.randomUUID(), spot(0, 0), 3, false, true, 1);
        final Plan plan = new Planner(around(0, 0, 100, 4), List.of(going, home(50, 0, 12)), SETTINGS,
                Preference.CLOSE, Streets.STRAIGHT).spread();
        assertThat(plan.people(going)).isEqualTo(3);
        assertThat(plan.opened()).isEmpty();
        assertThat(plan.pending()).isEqualTo(1);
    }

    @Test
    void eachPreferenceAsksForSomethingElse() {
        final List<Party> people = new ArrayList<>(around(0, 0, 100, 6));
        people.addAll(around(1200, 0, 100, 6));
        final List<Venue> homes = List.of(home(0, 0, 12), home(1200, 0, 12));
        assertThat(new Planner(people, homes, SETTINGS, Preference.CLOSE,
                Streets.STRAIGHT).spread().opened()).hasSize(2);
        assertThat(new Planner(people, homes, SETTINGS, Preference.FEW, Streets.STRAIGHT).spread().opened()).hasSize(1);
        // The one that already hosts a group rests, although it is a little closer.
        final Venue tired = new Venue(UUID.randomUUID(), spot(0, 0), 12, false, false, 2);
        final Venue rested = home(300, 0, 12);
        final List<Party> few = around(0, 0, 100, 7);
        assertThat(new Planner(few, List.of(tired, rested), SETTINGS, Preference.EVEN,
                Streets.STRAIGHT).spread().opened())
                .containsExactly(rested.id());
        final PlannerSettings noRest = new PlannerSettings(3000, 1000, 5, 8, 12, 0, 1);
        assertThat(new Planner(few, List.of(tired, rested), noRest, Preference.EVEN,
                Streets.STRAIGHT).spread().opened())
                .containsExactly(tired.id());
    }

    /** Every possible answer of small cases, one by one. */
    @ParameterizedTest
    @EnumSource(Goal.class)
    void itStaysCloseToTheVeryBestAnswer(Goal goal) {
        int same = 0;
        int missed = 0;
        double extra = 0;
        for (int each = 0; each < 150; each++) {
            final List<Party> people = new ArrayList<>(IntStream.range(0, 7).mapToObj(i -> one(random.nextInt(4000),
                    random.nextInt(4000), random.nextInt(6) == 0, random.nextInt(6) == 0)).toList());
            final List<Venue> homes = IntStream.range(0, 3).mapToObj(i -> new Venue(UUID.randomUUID(),
                    spot(random.nextInt(4000), random.nextInt(4000)), 2 + random.nextInt(4), random.nextBoolean(),
                    random.nextInt(4) == 0, random.nextInt(2))).toList();
            final Plan found = new Planner(people, homes, SMALL, goal.preference, Streets.STRAIGHT).spread();
            final Best best = new Best(people, homes, goal.preference);
            if (found.pending() > best.pending) {
                assertThat(found.pending() - best.pending).isEqualTo(1);
                missed++;
                continue;
            }
            final double gap = best.cost == 0 ? 0 : found.cost() / best.cost - 1;
            assertThat(gap).isGreaterThan(-1e-6);
            same += gap < 1e-6 ? 1 : 0;
            extra += gap;
        }
        // Measured on 2026-12-30: one in 150 leaves out one more person, and 139 to 143 are the very best.
        assertThat(missed).isLessThanOrEqualTo(2);
        assertThat(same).isGreaterThanOrEqualTo(135);
        assertThat(extra / 150).isLessThan(0.02);
    }

    @Test
    void aBigChurchIsPlannedInAMomentAndAlwaysTheSame() {
        final List<Party> people = new ArrayList<>(IntStream.range(0, 400).mapToObj(i ->
                one(random.nextInt(9000), random.nextInt(9000), false, i % 15 == 0)).toList());
        final List<Venue> homes = new ArrayList<>(IntStream.range(0, 60).mapToObj(i -> new Venue(UUID.randomUUID(),
                spot(random.nextInt(9000), random.nextInt(9000)), 6 + random.nextInt(8), i % 2 == 0, false, i % 3))
                .toList());
        final long start = System.nanoTime();
        final Plan plan = new Planner(people, homes, SETTINGS, Preference.CLOSE, Streets.STRAIGHT).spread();
        final Duration took = Duration.ofNanos(System.nanoTime() - start);
        assertThat(took).isLessThan(Duration.ofSeconds(20));
        plan.seats().forEach((venue, seated) -> assertThat(plan.people(venue)).isBetween(5, venue.room()));
        Collections.shuffle(people, random);
        Collections.shuffle(homes, random);
        assertThat(new Planner(people, homes, SETTINGS, Preference.CLOSE, Streets.STRAIGHT).spread().opened())
                .isEqualTo(plan.opened());
    }

    @Test
    void theSettingsAreChecked() {
        assertThat(SETTINGS.adjust(SETTINGS).version()).isEqualTo(2);
        for (final PlannerSettings wrong : List.of(new PlannerSettings(3000, 100, 5, 8, 12, 1, 1),
                new PlannerSettings(3000, 4000, 5, 8, 12, 1, 1), new PlannerSettings(20_000, 1000, 5, 8, 12, 1, 1),
                new PlannerSettings(3000, 1000, 4, 8, 12, 1, 1), new PlannerSettings(3000, 1000, 5, 4, 12, 1, 1),
                new PlannerSettings(3000, 1000, 5, 8, 7, 1, 1), new PlannerSettings(3000, 1000, 5, 8, 60, 1, 1),
                new PlannerSettings(3000, 1000, 5, 8, 12, 4, 1), new PlannerSettings(3000, 1000, 5, 8, 12, -1, 1),
                new PlannerSettings(3000, 1000, 5, 8, 12, 1, 2))) {
            assertThatThrownBy(() -> SETTINGS.adjust(wrong)).isInstanceOf(PlannerException.class);
        }
        assertThat(spot(0, 0)).hasToString("Spot[hidden]");
    }

    private List<Party> around(int east, int north, int spread, int people) {
        return IntStream.range(0, people).mapToObj(i -> one(east + random.nextInt(2 * spread) - spread,
                north + random.nextInt(2 * spread) - spread, false, false)).toList();
    }

    static Party one(int east, int north, boolean near, boolean stepFree) {
        return new Party(List.of(new Seeker(UUID.randomUUID(), spot(east, north), near, stepFree)));
    }

    private static Seeker seeker(int east, int north) {
        return new Seeker(UUID.randomUUID(), spot(east, north), false, false);
    }

    private static Venue home(int east, int north, int room) {
        return new Venue(UUID.randomUUID(), spot(east, north), room, false, false, 0);
    }

    static Spot spot(int east, int north) {
        return new Spot(LATITUDE + north * METER, LONGITUDE + east * METER);
    }

    private enum Goal {
        CLOSE(Preference.CLOSE), FEW(Preference.FEW), EVEN(Preference.EVEN);

        private final Preference preference;

        Goal(Preference preference) {
            this.preference = preference;
        }
    }

    /** The same rules, written again without any shortcut. */
    private static final class Best {
        private final List<Party> people;
        private final List<Venue> homes;
        private final Preference preference;
        private int pending = Integer.MAX_VALUE;
        private double cost;

        private Best(List<Party> people, List<Venue> homes, Preference preference) {
            this.people = people;
            this.homes = homes;
            this.preference = preference;
            tryAll(0, new int[people.size()]);
        }

        private void tryAll(int person, int[] at) {
            if (person == at.length) {
                weigh(at);
                return;
            }
            for (int home = -1; home < homes.size(); home++) {
                at[person] = home;
                tryAll(person + 1, at);
            }
        }

        private void weigh(int[] at) {
            final int left = (int) Arrays.stream(at).filter(each -> each < 0).count();
            if (left > pending) {
                return;
            }
            double total = 0;
            final Map<Integer, Integer> taken = new HashMap<>();
            for (int each = 0; each < at.length; each++) {
                if (at[each] < 0) {
                    continue;
                }
                final Seeker who = people.get(each).people().getFirst();
                final Venue home = homes.get(at[each]);
                final double away = who.spot().to(home.spot());
                if (away > (who.near() ? SMALL.nearReach() : SMALL.reach()) || who.stepFree() && !home.stepFree()) {
                    return;
                }
                total += away + Math.max(0, away - SMALL.reach() / 2.0) / 2;
                taken.merge(at[each], 1, Integer::sum);
            }
            for (final Map.Entry<Integer, Integer> each : taken.entrySet()) {
                final Venue home = homes.get(each.getKey());
                if (each.getValue() > home.room() || !home.going() && each.getValue() < SMALL.least()) {
                    return;
                }
                total += home.going() ? 0 : preference.opening() + preference.resting() * home.load()
                        + preference.uneven() * Math.abs(each.getValue() - Math.min(SMALL.ideal(), home.room()));
            }
            if (left < pending || total < cost) {
                pending = left;
                cost = total;
            }
        }
    }
}
