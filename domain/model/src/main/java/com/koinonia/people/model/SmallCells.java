package com.koinonia.people.model;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** Figures about so few people that they could tell who they are. They are shown without the number, as null. */
public final class SmallCells {
    public static final int MINIMUM = 5;

    private SmallCells() {
    }

    public static Integer hide(int people) {
        return isSmall(people) ? null : people;
    }

    /** Figures that do not add up to a total: hiding one is enough. */
    public static <K> Map<K, Integer> hideEach(Map<K, Integer> figures) {
        final Map<K, Integer> shown = new LinkedHashMap<>();
        figures.forEach((figure, people) -> shown.put(figure, hide(people)));
        return Collections.unmodifiableMap(shown);
    }

    /** Parts of the same total. If only one were hidden, a subtraction would find it: the next one goes with it. */
    public static <K> Map<K, Integer> hide(Map<K, Integer> parts) {
        final Map<K, Integer> shown = new LinkedHashMap<>(hideEach(parts));
        if (parts.values().stream().filter(SmallCells::isSmall).count() == 1) {
            parts.entrySet().stream().filter(part -> part.getValue() >= MINIMUM)
                    .min(Comparator.comparing(Map.Entry::getValue)).ifPresent(next -> shown.put(next.getKey(), null));
        }
        return Collections.unmodifiableMap(shown);
    }

    private static boolean isSmall(int people) {
        return people > 0 && people < MINIMUM;
    }
}
