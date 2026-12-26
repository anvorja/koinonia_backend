package com.koinonia.nearby.model;

/** How far someone is, in steps. The exact distance is never said. */
public enum Closeness {
    /** The same building, residential unit or block. */
    STEPS(100),
    HALF_KM(500),
    ONE_KM(1000),
    TWO_KM(2000),
    FIVE_KM(5000);

    private final int meters;

    Closeness(int meters) {
        this.meters = meters;
    }

    public int meters() {
        return meters;
    }

    /** @param meters up to the longest one */
    public static Closeness of(double meters) {
        for (final Closeness each : values()) {
            if (meters <= each.meters) {
                return each;
            }
        }
        return FIVE_KM;
    }
}
