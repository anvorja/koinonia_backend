package com.koinonia.planner.model;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.DoubleStream;

/**
 * Who would go where. It never leaves the server: what is shown are quantities.
 *
 * @param seats who would go to each home that is used
 * @param left  those for whom there is no place
 * @param ways  what each one of them would walk, in meters
 * @param cost  the smaller, the better, among plans that leave out the same number
 */
public record Plan(Map<Venue, List<Party>> seats, List<Party> left, Map<Party, Double> ways, double cost) {
    public Plan {
        seats = Map.copyOf(seats);
        left = List.copyOf(left);
        ways = Map.copyOf(ways);
    }

    public int pending() {
        return left.stream().mapToInt(Party::size).sum();
    }

    public int seated() {
        return seats.values().stream().flatMap(List::stream).mapToInt(Party::size).sum();
    }

    public int people(Venue venue) {
        return seats.getOrDefault(venue, List.of()).stream().mapToInt(Party::size).sum();
    }

    /** The homes where a group would begin. */
    public Set<UUID> opened() {
        return seats.keySet().stream().filter(each -> !each.going()).map(Venue::id).collect(Collectors.toSet());
    }

    /** First nobody without a place, then the shortest way. */
    boolean isBetterThan(Plan other) {
        return other == null || pending() < other.pending()
                || pending() == other.pending() && cost < other.cost - 1e-6;
    }

    /** In meters. */
    public double average(Venue venue) {
        return distances(venue).average().orElse(0);
    }

    public double farthest(Venue venue) {
        return distances(venue).max().orElse(0);
    }

    public int beyond(Venue venue, double meters) {
        return (int) distances(venue).filter(each -> each > meters).count();
    }

    public double average() {
        return seats.keySet().stream().flatMapToDouble(this::distances).average().orElse(0);
    }

    private DoubleStream distances(Venue venue) {
        return seats.getOrDefault(venue, List.of()).stream()
                .flatMapToDouble(each -> DoubleStream.generate(() -> ways.get(each)).limit(each.size()));
    }
}
