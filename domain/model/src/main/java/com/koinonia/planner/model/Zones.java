package com.koinonia.planner.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Where people live close to each other, without saying beforehand how many places there are: HDBSCAN. Whoever lives
 * far from everyone stays out. What it finds are never borders: someone may go to the home of another zone.
 */
public final class Zones {
    /** Neighbours that make a place crowded. */
    private static final int NEIGHBOURS = 3;
    /** Two people closer than this are in the same place. */
    private static final double SAME_PLACE = 50;
    private static final int ROUNDS = 200;
    private static final double ENOUGH = 1e-9;
    private static final double NEEDS_NEAR = 2;
    private static final double NEEDS_STEP_FREE = 3;

    private Zones() {
    }

    /**
     * @param least people of a zone
     * @param gap   in meters: nobody is in a zone whose closest people are farther
     */
    public static List<List<Seeker>> of(List<Seeker> people, int least, double gap) {
        final int all = people.size();
        if (all < least) {
            return List.of();
        }
        final double[][] away = new double[all][all];
        for (int one = 0; one < all; one++) {
            for (int other = 0; other < all; other++) {
                away[one][other] = people.get(one).spot().to(people.get(other).spot());
            }
        }
        final double[] core = new double[all];
        for (int each = 0; each < all; each++) {
            final double[] sorted = away[each].clone();
            Arrays.sort(sorted);
            core[each] = sorted[Math.min(NEIGHBOURS, all - 1)];
        }
        final List<List<Seeker>> zones = new ArrayList<>();
        for (final Node root : tree(away, core, gap)) {
            if (root.size() >= least) {
                best(root, 1 / gap, least).zones.forEach(zone -> zones.add(zone.people().stream().map(people::get)
                        .toList()));
            }
        }
        zones.sort(Comparator.<List<Seeker>>comparingInt(List::size).reversed());
        return zones;
    }

    /** The shortest lines that join everyone, and then who joins whom, from the closest ones. */
    private static List<Node> tree(double[][] away, double[] core, double gap) {
        final int all = core.length;
        final double[] shortest = new double[all];
        final int[] from = new int[all];
        final boolean[] joined = new boolean[all];
        Arrays.fill(shortest, Double.POSITIVE_INFINITY);
        final List<Line> lines = new ArrayList<>();
        int last = 0;
        joined[0] = true;
        for (int count = 1; count < all; count++) {
            int next = -1;
            for (int each = 0; each < all; each++) {
                if (joined[each]) {
                    continue;
                }
                final double reach = Math.max(away[last][each], Math.max(core[last], core[each]));
                if (reach < shortest[each]) {
                    shortest[each] = reach;
                    from[each] = last;
                }
                if (next < 0 || shortest[each] < shortest[next]) {
                    next = each;
                }
            }
            lines.add(new Line(from[next], next, shortest[next]));
            joined[next] = true;
            last = next;
        }
        lines.sort(Comparator.comparingDouble(Line::length));
        final Node[] of = new Node[all];
        for (int each = 0; each < all; each++) {
            of[each] = new Node(List.of(each), null, null, 0);
        }
        for (final Line line : lines) {
            if (line.length <= gap) {
                final Node one = of[line.one];
                final Node other = of[line.other];
                final List<Integer> both = new ArrayList<>(one.people);
                both.addAll(other.people);
                final Node union = new Node(both, one, other, Math.max(line.length, SAME_PLACE));
                both.forEach(each -> of[each] = union);
            }
        }
        final List<Node> roots = new ArrayList<>();
        for (final Node each : of) {
            if (roots.stream().noneMatch(root -> root == each)) {
                roots.add(each);
            }
        }
        return roots;
    }

    /** A zone, or the smaller ones inside it when they last longer. */
    private static Found best(Node zone, double born, int least) {
        double own = 0;
        Node now = zone;
        while (true) {
            final double here = now.one == null ? 1 / SAME_PLACE : 1 / now.length;
            final boolean one = now.one != null && now.one.size() >= least;
            final boolean other = now.one != null && now.other.size() >= least;
            if (one && other && here > born) {
                own += now.size() * (here - born);
                final Found left = best(now.one, here, least);
                final Found right = best(now.other, here, least);
                if (left.worth + right.worth > own) {
                    final List<Node> both = new ArrayList<>(left.zones);
                    both.addAll(right.zones);
                    return new Found(left.worth + right.worth, both);
                }
                return new Found(own, List.of(zone));
            }
            if (!one && !other) {
                return new Found(own + now.size() * Math.max(0, here - born), List.of(zone));
            }
            // A few stay out, and the zone goes on without them.
            final Node bigger = now.one.size() >= now.other.size() ? now.one : now.other;
            own += (now.size() - bigger.size()) * Math.max(0, here - born);
            now = bigger;
        }
    }

    /**
     * The point that is closest to all of them together: the weighted geometric median. It is only a hint for who
     * looks for a home, so it is told as a neighbourhood: a point could be the door of someone who offered nothing.
     */
    public static Spot middle(List<Seeker> people) {
        double latitude = people.stream().mapToDouble(each -> each.spot().latitude()).average().orElseThrow();
        double longitude = people.stream().mapToDouble(each -> each.spot().longitude()).average().orElseThrow();
        for (int round = 0; round < ROUNDS; round++) {
            final Spot now = new Spot(latitude, longitude);
            double weights = 0;
            double north = 0;
            double east = 0;
            for (final Seeker each : people) {
                final double weight = weight(each) / Math.max(1, now.to(each.spot()));
                weights += weight;
                north += weight * each.spot().latitude();
                east += weight * each.spot().longitude();
            }
            final boolean still = Math.abs(north / weights - latitude) < ENOUGH
                    && Math.abs(east / weights - longitude) < ENOUGH;
            latitude = north / weights;
            longitude = east / weights;
            if (still) {
                break;
            }
        }
        return new Spot(latitude, longitude);
    }

    /** For whom the way is harder, it counts more. */
    private static double weight(Seeker seeker) {
        return Math.max(seeker.near() ? NEEDS_NEAR : 1, seeker.stepFree() ? NEEDS_STEP_FREE : 1);
    }

    private record Line(int one, int other, double length) {
    }

    /** @param one {@code null} for a person alone, like {@code other} */
    private record Node(List<Integer> people, Node one, Node other, double length) {
        int size() {
            return people.size();
        }
    }

    private record Found(double worth, List<Node> zones) {
    }
}
