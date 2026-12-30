package com.koinonia.territory.model;

import com.koinonia.shared.Headcount;

/**
 * What an area has and what it lacks. It is a sign to look there, never a decision: people open the groups.
 *
 * @param groups open ones in the area
 * @param free   places left in them
 * @param near   places left in the areas that touch it
 */
public record Coverage(Area area, Headcount interested, int groups, int free, int near, State state) {

    /** @param needed how many people make a new group worth it; a hidden number never raises the flag */
    public static Coverage of(Area area, int interested, int groups, int free, int near, int needed) {
        final State state;
        if (interested < Math.max(needed, Headcount.SHOWN_FROM)) {
            state = State.FEW;
        } else {
            state = free + near < interested ? State.NEEDS_GROUP : State.COVERED;
        }
        return new Coverage(area, Headcount.of(interested), groups, free, near, state);
    }

    public enum State {
        NEEDS_GROUP,
        COVERED,
        FEW
    }
}
