package com.koinonia.planner.model;

import java.util.function.ToDoubleFunction;

/** How far people walk or drive to a home. */
@FunctionalInterface
public interface Streets {
    /** As a bird flies, where there is nothing better. */
    Streets STRAIGHT = (home, farthest) -> home::to;

    /**
     * @param farthest beyond it nobody goes: any answer that is greater is enough
     * @return the way to that home from anywhere, in meters
     */
    ToDoubleFunction<Spot> to(Spot home, double farthest);
}
