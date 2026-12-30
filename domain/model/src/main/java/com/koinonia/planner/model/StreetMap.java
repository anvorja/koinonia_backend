package com.koinonia.planner.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.ToDoubleFunction;
import java.util.zip.GZIPInputStream;

/**
 * The streets of Cali, read once. Nobody is asked for a way, so no home ever leaves the server. It knows neither slopes
 * nor traffic. FUENTE.md, next to the file, says where it comes from.
 */
public final class StreetMap implements Streets {
    /** The streets of Cali are this much longer than a straight line, for homes that are off the map. */
    static final double DETOUR = 1.4;
    private static final String FILE = "/planner/calles-cali.bin.gz";
    private static final double MICRO = 1e-6;
    /** Side of a square of the index, in degrees: some 220 meters. */
    private static final double SQUARE = 0.002;
    /** A home farther than this from every street is not on the map. */
    private static final double OFF_THE_MAP = 200;
    private static final int LAST_BITS = 0x7F;
    private static final int GROUP = 7;

    private final Spot[] corners;
    private final int[] first;
    private final int[] next;
    private final int[] meters;
    private final Map<Long, int[]> index = new HashMap<>();

    public StreetMap() {
        try (InputStream file = StreetMap.class.getResourceAsStream(FILE);
             DataInputStream data = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file)))) {
            this.corners = corners(data);
            final int[][] ways = ways(data, corners.length);
            this.first = ways[0];
            this.next = ways[1];
            this.meters = ways[2];
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        for (int corner = 0; corner < corners.length; corner++) {
            final int each = corner;
            index.merge(square(corners[corner], 0, 0), new int[] {each}, (all, one) -> {
                final int[] more = Arrays.copyOf(all, all.length + 1);
                more[all.length] = one[0];
                return more;
            });
        }
    }

    private static Spot[] corners(DataInputStream data) throws IOException {
        final Spot[] all = new Spot[number(data)];
        int latitude = 0;
        int longitude = 0;
        for (int each = 0; each < all.length; each++) {
            latitude += signed(number(data));
            longitude += signed(number(data));
            all[each] = new Spot(latitude * MICRO, longitude * MICRO);
        }
        return all;
    }

    /** Each street is written once, from its first corner, and is walked both ways. */
    private static int[][] ways(DataInputStream data, int corners) throws IOException {
        final int[][] written = new int[corners][];
        final int[] first = new int[corners + 1];
        for (int from = 0; from < corners; from++) {
            final int[] each = new int[2 * number(data)];
            int to = from;
            for (int way = 0; way < each.length; way += 2) {
                to += number(data);
                each[way] = to;
                each[way + 1] = number(data);
                first[from + 1]++;
                first[to + 1]++;
            }
            written[from] = each;
        }
        for (int corner = 0; corner < corners; corner++) {
            first[corner + 1] += first[corner];
        }
        final int[] free = first.clone();
        final int[] next = new int[first[corners]];
        final int[] meters = new int[first[corners]];
        for (int from = 0; from < corners; from++) {
            for (int way = 0; way < written[from].length; way += 2) {
                final int to = written[from][way];
                next[free[from]] = to;
                meters[free[from]++] = written[from][way + 1];
                next[free[to]] = from;
                meters[free[to]++] = written[from][way + 1];
            }
        }
        return new int[][] {first, next, meters};
    }

    private static int number(DataInputStream data) throws IOException {
        int value = 0;
        for (int shift = 0; ; shift += GROUP) {
            final int each = data.readUnsignedByte();
            value |= (each & LAST_BITS) << shift;
            if (each <= LAST_BITS) {
                return value;
            }
        }
    }

    private static int signed(int value) {
        return value >>> 1 ^ -(value & 1);
    }

    private static long square(Spot spot, int up, int right) {
        return (long) (Math.floor(spot.latitude() / SQUARE) + up) << Integer.SIZE
                ^ (long) (Math.floor(spot.longitude() / SQUARE) + right) & 0xFFFFFFFFL;
    }

    @Override
    public ToDoubleFunction<Spot> to(Spot home, double farthest) {
        final int start = closest(home);
        if (start < 0) {
            return from -> from.to(home) * DETOUR;
        }
        final double door = home.to(corners[start]);
        final double[] ways = walk(start, farthest);
        return from -> {
            final int corner = closest(from);
            if (corner < 0) {
                return from.to(home) * DETOUR;
            }
            // Neighbours do not go through the corner.
            return corner == start ? from.to(home) : from.to(corners[corner]) + ways[corner] + door;
        };
    }

    /** @return the closest corner, or -1 off the map */
    private int closest(Spot spot) {
        int best = -1;
        double away = OFF_THE_MAP;
        for (int up = -1; up <= 1; up++) {
            for (int right = -1; right <= 1; right++) {
                for (final int each : index.getOrDefault(square(spot, up, right), new int[0])) {
                    final double distance = spot.to(corners[each]);
                    if (distance < away) {
                        away = distance;
                        best = each;
                    }
                }
            }
        }
        return best;
    }

    /** The shortest way to every corner, by Dijkstra. What is farther stays infinite. */
    private double[] walk(int start, double farthest) {
        final double[] ways = new double[corners.length];
        Arrays.fill(ways, Double.POSITIVE_INFINITY);
        ways[start] = 0;
        final PriorityQueue<Step> open = new PriorityQueue<>();
        open.add(new Step(start, 0));
        while (!open.isEmpty()) {
            final Step step = open.poll();
            if (step.away > ways[step.corner]) {
                continue;
            }
            for (int way = first[step.corner]; way < first[step.corner + 1]; way++) {
                final double away = step.away + meters[way];
                if (away <= farthest && away < ways[next[way]]) {
                    ways[next[way]] = away;
                    open.add(new Step(next[way], away));
                }
            }
        }
        return ways;
    }

    private record Step(int corner, double away) implements Comparable<Step> {
        @Override
        public int compareTo(Step other) {
            return Double.compare(away, other.away);
        }
    }
}
