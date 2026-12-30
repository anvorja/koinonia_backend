package com.koinonia.planner.model;

/**
 * What matters more once nobody can be given a better chance of a place. In meters walked by one person, so it can be
 * compared with the way.
 *
 * @param opening of using one more home
 * @param resting of asking a home that already hosts a group, for each one
 * @param uneven  of each person away from the ideal size
 */
public record Preference(double opening, double resting, double uneven) {
    /** The shortest way. */
    public static final Preference CLOSE = new Preference(500, 2000, 20);
    /** The fewest homes. */
    public static final Preference FEW = new Preference(12_000, 4000, 20);
    /** Homes that rest and groups of the same size. */
    public static final Preference EVEN = new Preference(2000, 15_000, 700);

    Preference resting(int level) {
        return new Preference(opening, resting * level, uneven);
    }
}
