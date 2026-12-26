package com.koinonia.nearby.model;

/** A point on the map, in degrees. */
public record Place(double latitude, double longitude) {
    private static final double EARTH_RADIUS = 6_371_000;
    private static final double METERS_PER_DEGREE = Math.toRadians(1) * EARTH_RADIUS;
    private static final double PRECISION = 1e5;
    /** The Valle del Cauca and the north of the Cauca: the places where the people of the church live. */
    private static final Area SERVED = new Area(2.7, 5.1, -77.6, -75.6);

    public Place {
        latitude = Math.round(latitude * PRECISION) / PRECISION;
        longitude = Math.round(longitude * PRECISION) / PRECISION;
    }

    public static Place home(double latitude, double longitude) {
        if (!(latitude >= SERVED.south && latitude <= SERVED.north && longitude >= SERVED.west
                && longitude <= SERVED.east)) {
            throw NearbyException.invalid("Ese punto queda fuera de la zona de la iglesia. Acerca el mapa a tu casa.");
        }
        return new Place(latitude, longitude);
    }

    /** In meters and in a straight line. */
    public double distanceTo(Place other) {
        final double north = Math.toRadians(other.latitude - latitude);
        final double east = Math.toRadians(other.longitude - longitude);
        final double half = Math.pow(Math.sin(north / 2), 2) + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(other.latitude)) * Math.pow(Math.sin(east / 2), 2);
        return 2 * EARTH_RADIUS * Math.asin(Math.sqrt(half));
    }

    Place moved(double meters, double direction) {
        return new Place(latitude + degrees(meters * Math.sin(direction)),
                longitude + degrees(meters * Math.cos(direction)) / narrowing());
    }

    /** A square with everything within that distance, and a little more. */
    public Area around(double meters) {
        final double tall = degrees(meters * 1.01);
        final double wide = tall / narrowing();
        return new Area(latitude - tall, latitude + tall, longitude - wide, longitude + wide);
    }

    private static double degrees(double meters) {
        return meters / METERS_PER_DEGREE;
    }

    private double narrowing() {
        return Math.cos(Math.toRadians(latitude));
    }

    /** Where someone lives must not end in the record of the server. */
    @Override
    public String toString() {
        return "Place[hidden]";
    }

    public record Area(double south, double north, double west, double east) {
        @Override
        public String toString() {
            return "Area[hidden]";
        }
    }
}
