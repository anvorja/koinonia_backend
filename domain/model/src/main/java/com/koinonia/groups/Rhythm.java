package com.koinonia.groups;

import java.time.LocalDate;

/** How often people meet in a home, or how often someone lets them. */
public enum Rhythm {
    EVERY_WEEK(5),
    /** The first and the third time that the day comes in a month: never two weeks in a row. */
    TWICE_A_MONTH(2),
    /** The first time. */
    ONCE_A_MONTH(1),
    LAST_WEEK(1);

    private static final int WEEK = 7;
    private static final int THIRD = 3;

    private final int times;

    Rhythm(int times) {
        this.times = times;
    }

    /** @param day one that falls on the day of the week in which they meet */
    public boolean meets(LocalDate day) {
        final int time = (day.getDayOfMonth() - 1) / WEEK + 1;
        return switch (this) {
            case EVERY_WEEK -> true;
            case TWICE_A_MONTH -> time == 1 || time == THIRD;
            case ONCE_A_MONTH -> time == 1;
            case LAST_WEEK -> day.plusDays(WEEK).getMonth() != day.getMonth();
        };
    }

    /** Whether a home that allows this much has place for {@code more}, besides what it already hosts. */
    public boolean allows(Rhythm more, boolean restWeek, Iterable<Rhythm> already) {
        if (this == LAST_WEEK && more != LAST_WEEK || restWeek && more == EVERY_WEEK) {
            return false;
        }
        int used = more.times;
        for (final Rhythm each : already) {
            if (restWeek) {
                // Two groups could meet in weeks that follow each other.
                return false;
            }
            used += each.times;
        }
        return this == EVERY_WEEK || used <= times;
    }
}
