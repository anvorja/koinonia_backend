package com.koinonia.planner.model;

/** Where someone lives, only to measure. It is never shown, kept nor written anywhere. */
public record Spot(double latitude, double longitude) {
    private static final double EARTH_RADIUS = 6_371_000;

    /** In meters and in a straight line: {@link Streets} says how long the way is. */
    public double to(Spot other) {
        final double north = Math.toRadians(other.latitude - latitude);
        final double east = Math.toRadians(other.longitude - longitude);
        final double half = Math.pow(Math.sin(north / 2), 2) + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(other.latitude)) * Math.pow(Math.sin(east / 2), 2);
        return 2 * EARTH_RADIUS * Math.asin(Math.min(1, Math.sqrt(half)));
    }

    @Override
    public String toString() {
        return "Spot[hidden]";
    }
}
