package com.koinonia.nearby;

import java.util.List;

/** Public API of the nearby module: the points that the community sees on the map, only to count them by area. */
public interface ShownHomes {
    /** One for each person who chose to appear. Never where they live, nor who they are. */
    List<HomePlaces.Point> points();
}
