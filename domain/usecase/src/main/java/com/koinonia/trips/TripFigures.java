package com.koinonia.trips;

/** Public API of the trips module: what there is, without saying who drives nor who goes. */
public interface TripFigures {
    Count upcoming();

    /**
     * Only trips that still leave and take people.
     *
     * @param free  seats that nobody has, as the community sees them
     * @param asked seats that wait for an answer of the driver
     */
    record Count(int trips, int free, int asked) {
    }
}
