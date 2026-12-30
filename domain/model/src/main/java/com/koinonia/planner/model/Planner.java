package com.koinonia.planner.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Chooses homes and says who would go to each one: the capacitated facility location problem. First it leaves out as
 * few people as possible; among those, the way and what the {@link Preference} asks for.
 *
 * <p>It improves a first answer until no single change helps, so it is quick and always gives the same. It is not
 * always the very best one: its test measures how far it stays from it.
 */
public final class Planner {
    /** With more people, exchanging two of them is only tried at the end. */
    private static final int MANY = 60;
    private static final int PASSES = 12;
    /** Answers that are weighed from each start, fewer when each one takes longer. */
    private static final int TRIES = 24_000;
    private static final int TRIES_MOST = 1500;
    private static final int TRIES_LEAST = 100;
    /** With so few homes, every combination is weighed. */
    private static final int FEW_HOMES = 9;
    private static final int CLOSEST = 5;
    private static final double LONG_WAY = 0.5;

    private final List<Party> parties;
    private final List<Venue> venues;
    private final PlannerSettings settings;
    private final Preference preference;
    private final double[][] ways;
    private final double[][] costs;
    private final Map<Set<Integer>, Plan> known = new HashMap<>();
    private int tries;

    /** @param venues only those that may be used: whoever did not offer their home is not here */
    public Planner(List<Party> parties, List<Venue> venues, PlannerSettings settings, Preference preference,
                   Streets streets) {
        // The same people and homes give the same answer, whatever order they come in.
        this.parties = parties.stream().sorted(Comparator.comparing(each -> each.people().getFirst().id())).toList();
        this.venues = venues.stream().sorted(Comparator.comparing(Venue::id)).toList();
        this.settings = settings;
        this.preference = preference.resting(settings.rest());
        final List<ToDoubleFunction<Spot>> doors = this.venues.stream()
                .map(each -> streets.to(each.spot(), settings.reach())).toList();
        this.ways = this.parties.stream().map(party -> doors.stream()
                .mapToDouble(each -> each.applyAsDouble(party.spot())).toArray()).toArray(double[][]::new);
        this.costs = IntStream.range(0, this.parties.size()).mapToObj(party -> IntStream.range(0, this.venues.size())
                .mapToDouble(venue -> cost(this.parties.get(party), this.venues.get(venue), ways[party][venue]))
                .toArray()).toArray(double[][]::new);
    }

    /** What cannot be is infinite: nothing makes up for it. */
    private double cost(Party party, Venue venue, double away) {
        final double most = party.near() ? settings.nearReach() : settings.reach();
        if (away > most || party.stepFree() && !venue.stepFree() || party.size() > venue.room()) {
            return Double.POSITIVE_INFINITY;
        }
        // A very long way for one is worse than two short ones.
        return party.size() * (away + LONG_WAY * Math.max(0, away - settings.reach() / 2.0));
    }

    /** Only with this home. */
    public Plan with(Venue venue) {
        return evaluate(Set.of(venues.indexOf(venue)), true);
    }

    /** With as many homes as they need, and the groups that already go on. */
    public Plan spread() {
        final Set<Integer> going = new HashSet<>();
        IntStream.range(0, venues.size()).filter(each -> venues.get(each).going()).forEach(going::add);
        // From nothing and from everything: one finds what the other does not.
        Plan best = null;
        for (final Set<Integer> start : starts(going)) {
            final Plan plan = improve(start, going);
            if (plan.isBetterThan(best)) {
                best = plan;
            }
        }
        final Plan last = evaluate(indexes(best, going), true);
        return last.isBetterThan(best) ? last : best;
    }

    private List<Set<Integer>> starts(Set<Integer> going) {
        final List<Integer> free = all().stream().filter(each -> !going.contains(each)).sorted().toList();
        if (free.size() > FEW_HOMES) {
            return List.of(going, all());
        }
        return IntStream.range(0, 1 << free.size()).mapToObj(chosen -> {
            final Set<Integer> used = new HashSet<>(going);
            IntStream.range(0, free.size()).filter(each -> (chosen >> each & 1) == 1).map(free::get)
                    .forEach(used::add);
            return Set.copyOf(used);
        }).toList();
    }

    private Set<Integer> all() {
        return IntStream.range(0, venues.size()).boxed().collect(Collectors.toSet());
    }

    /** The homes of a plan, because those with too few people did not begin. */
    private Set<Integer> indexes(Plan plan, Set<Integer> going) {
        final Set<Integer> used = new HashSet<>(going);
        plan.seats().keySet().forEach(each -> used.add(venues.indexOf(each)));
        return used;
    }

    private Plan improve(Set<Integer> start, Set<Integer> going) {
        final int most = tries + Math.clamp(TRIES / Math.max(1, parties.size()), TRIES_LEAST, TRIES_MOST);
        Plan best = evaluate(start, false);
        boolean better = true;
        while (better) {
            better = false;
            for (final Set<Integer> next : around(indexes(best, going), going)) {
                if (tries >= most) {
                    return best;
                }
                final Plan plan = evaluate(next, false);
                if (plan.isBetterThan(best)) {
                    best = plan;
                    better = true;
                    break;
                }
            }
        }
        return best;
    }

    /** One home less, one more, or one instead of another that is close. */
    private List<Set<Integer>> around(Set<Integer> open, Set<Integer> going) {
        final List<Set<Integer>> all = new ArrayList<>();
        final List<Integer> closed = IntStream.range(0, venues.size()).filter(each -> !open.contains(each)).boxed()
                .toList();
        final List<Integer> removable = open.stream().filter(each -> !going.contains(each)).sorted().toList();
        removable.forEach(each -> all.add(changed(open, each, null)));
        closed.forEach(each -> all.add(changed(open, null, each)));
        removable.forEach(out -> closed.stream().sorted(Comparator.comparingDouble(in ->
                        venues.get(out).spot().to(venues.get(in).spot()))).limit(CLOSEST)
                .forEach(in -> all.add(changed(open, out, in))));
        return all;
    }

    private static Set<Integer> changed(Set<Integer> open, Integer out, Integer in) {
        final Set<Integer> next = new HashSet<>(open);
        next.remove(out);
        if (in != null) {
            next.add(in);
        }
        return Set.copyOf(next);
    }

    private Plan evaluate(Set<Integer> open, boolean thorough) {
        final Plan before = thorough ? null : known.get(open);
        if (before != null) {
            return before;
        }
        tries++;
        final Set<Integer> used = new HashSet<>(open);
        while (true) {
            final Seating seating = new Seating(used);
            seating.fill();
            seating.complete();
            seating.improve(thorough || parties.size() <= MANY);
            // A new group with too few people does not begin. The smallest goes first, and its people look again.
            final Integer small = used.stream().filter(each -> !venues.get(each).going())
                    .filter(each -> seating.taken[each] < settings.least())
                    .min(Comparator.<Integer>comparingInt(each -> seating.taken[each])
                            .thenComparing(Comparator.naturalOrder())).orElse(null);
            if (small == null) {
                final Plan plan = seating.plan();
                if (!thorough) {
                    known.put(open, plan);
                }
                return plan;
            }
            used.remove(small);
        }
    }

    /** Who sits where, for some homes. */
    private final class Seating {
        private final int[] open;
        private final int[] at = new int[parties.size()];
        private final int[] taken = new int[venues.size()];

        private Seating(Set<Integer> used) {
            this.open = used.stream().mapToInt(Integer::intValue).sorted().toArray();
            Arrays.fill(at, -1);
        }

        /** Whoever has fewer choices, or loses more with the second one, chooses first. */
        private void fill() {
            final double[] regret = new double[at.length];
            for (int party = 0; party < at.length; party++) {
                double first = Double.POSITIVE_INFINITY;
                double second = Double.POSITIVE_INFINITY;
                for (final int venue : open) {
                    final double cost = costs[party][venue];
                    if (cost < first) {
                        second = first;
                        first = cost;
                    } else if (cost < second) {
                        second = cost;
                    }
                }
                regret[party] = Double.isInfinite(first) ? -1 : second - first;
            }
            IntStream.range(0, at.length).boxed()
                    .sorted(Comparator.<Integer>comparingDouble(each -> -regret[each])
                            .thenComparingInt(each -> -parties.get(each).size()).thenComparing(each -> each))
                    .forEach(party -> sit(party, closest(party, parties.get(party).size())));
            for (int party = 0; party < at.length; party++) {
                if (at[party] < 0) {
                    makeRoom(party, new HashSet<>());
                }
            }
        }

        private int closest(int party, int size) {
            int best = -1;
            for (final int venue : open) {
                if (free(venue) >= size && Double.isFinite(costs[party][venue])
                        && (best < 0 || costs[party][venue] < costs[party][best])) {
                    best = venue;
                }
            }
            return best;
        }

        /** Someone who has another place moves there, and perhaps another one after them. */
        private boolean makeRoom(int party, Set<Integer> seen) {
            final int size = parties.get(party).size();
            final int direct = closest(party, size);
            if (direct >= 0) {
                sit(party, direct);
                return true;
            }
            for (final int venue : open) {
                if (Double.isInfinite(costs[party][venue]) || !seen.add(venue)) {
                    continue;
                }
                for (int other = 0; other < at.length; other++) {
                    if (at[other] != venue || free(venue) + parties.get(other).size() < size) {
                        continue;
                    }
                    stand(other);
                    sit(party, venue);
                    if (makeRoom(other, seen)) {
                        return true;
                    }
                    stand(party);
                    sit(other, venue);
                }
            }
            return false;
        }

        /** A new group that lacks a few people asks those who may choose. */
        private void complete() {
            for (final int venue : open) {
                if (venues.get(venue).going() || taken[venue] >= settings.least()) {
                    continue;
                }
                final int[] before = at.clone();
                final List<Integer> willing = IntStream.range(0, at.length).filter(each -> at[each] != venue)
                        .filter(each -> Double.isFinite(costs[each][venue])).boxed()
                        .sorted(Comparator.comparingDouble(each -> costs[each][venue]
                                - (at[each] < 0 ? 0 : costs[each][at[each]]))).toList();
                for (final int each : willing) {
                    if (taken[venue] < settings.least() && free(venue) >= parties.get(each).size()
                            && maySpare(each)) {
                        stand(each);
                        sit(each, venue);
                    }
                }
                if (taken[venue] < settings.least()) {
                    for (int each = 0; each < at.length; each++) {
                        stand(each);
                        sit(each, before[each]);
                    }
                }
            }
        }

        private boolean maySpare(int party) {
            final int from = at[party];
            return from < 0 || venues.get(from).going()
                    || taken[from] - parties.get(party).size() >= settings.least() || taken[from] < settings.least();
        }

        private void improve(boolean exchanging) {
            boolean better = true;
            for (int pass = 0; better && pass < PASSES; pass++) {
                better = false;
                for (int party = 0; party < at.length; party++) {
                    better |= at[party] >= 0 && move(party);
                    better |= exchanging && at[party] >= 0 && exchange(party);
                }
            }
        }

        private boolean move(int party) {
            final int from = at[party];
            final int size = parties.get(party).size();
            for (final int to : open) {
                if (to != from && free(to) >= size && maySpare(party)
                        && costs[party][to] + sizes(from, -size) + sizes(to, size)
                        < costs[party][from] + sizes(from, 0) + sizes(to, 0) - 1e-6) {
                    stand(party);
                    sit(party, to);
                    return true;
                }
            }
            return false;
        }

        private boolean exchange(int party) {
            for (int other = party + 1; other < at.length; other++) {
                final int here = at[party];
                final int there = at[other];
                final int more = parties.get(other).size() - parties.get(party).size();
                if (there >= 0 && there != here && free(here) >= more && free(there) >= -more
                        && costs[party][there] + costs[other][here] + sizes(here, more) + sizes(there, -more)
                        < costs[party][here] + costs[other][there] + sizes(here, 0) + sizes(there, 0) - 1e-6) {
                    stand(party);
                    stand(other);
                    sit(party, there);
                    sit(other, here);
                    return true;
                }
            }
            return false;
        }

        private double sizes(int venue, int change) {
            final int people = taken[venue] + change;
            return venues.get(venue).going() || people == 0 ? 0
                    : preference.uneven() * Math.abs(people - Math.min(settings.ideal(), venues.get(venue).room()));
        }

        private int free(int venue) {
            return venues.get(venue).room() - taken[venue];
        }

        private void sit(int party, int venue) {
            at[party] = venue;
            if (venue >= 0) {
                taken[venue] += parties.get(party).size();
            }
        }

        private void stand(int party) {
            if (at[party] >= 0) {
                taken[at[party]] -= parties.get(party).size();
                at[party] = -1;
            }
        }

        private Plan plan() {
            final Map<Venue, List<Party>> seats = new LinkedHashMap<>();
            final List<Party> left = new ArrayList<>();
            final Map<Party, Double> walks = new HashMap<>();
            double cost = 0;
            for (int party = 0; party < at.length; party++) {
                if (at[party] < 0) {
                    left.add(parties.get(party));
                } else {
                    seats.computeIfAbsent(venues.get(at[party]), each -> new ArrayList<>()).add(parties.get(party));
                    walks.put(parties.get(party), ways[party][at[party]]);
                    cost += costs[party][at[party]];
                }
            }
            for (final int venue : open) {
                final Venue each = venues.get(venue);
                cost += each.going() || taken[venue] == 0 ? 0
                        : preference.opening() + preference.resting() * each.load() + sizes(venue, 0);
            }
            return new Plan(seats, left, walks, cost);
        }
    }
}
