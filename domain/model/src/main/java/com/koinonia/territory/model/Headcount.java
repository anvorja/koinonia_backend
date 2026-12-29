package com.koinonia.territory.model;

import java.util.Collection;

/**
 * How many people, without pointing at anyone when they are few.
 *
 * @param number {@code null} when it is hidden
 */
public record Headcount(Integer number) {
    /** With fewer, someone who knows the area could tell who they are. */
    public static final int SHOWN_FROM = 5;

    public static Headcount of(int people) {
        return new Headcount(people > 0 && people < SHOWN_FROM ? null : people);
    }

    /** Hidden too when taking away the numbers that are shown would give a small one. */
    public static Headcount total(Collection<Integer> counts) {
        final int hidden = counts.stream().filter(each -> each < SHOWN_FROM).mapToInt(Integer::intValue).sum();
        return hidden > 0 && hidden < SHOWN_FROM ? new Headcount(null)
                : new Headcount(counts.stream().mapToInt(Integer::intValue).sum());
    }
}
