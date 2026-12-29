package com.koinonia.territory.model;

import java.util.Locale;
import java.util.Set;

/**
 * Part of the city, as the city drew it.
 *
 * @param label  its name, with the comuna when another one is called the same
 * @param comuna {@code null} outside the urban part
 * @param near   codes of those that touch it
 */
public record Area(String code, String name, String label, Kind kind, String comuna, Set<String> near) {
    public Area {
        near = Set.copyOf(near);
    }

    Area labelled(boolean repeated) {
        if (!repeated) {
            return this;
        }
        final String where = comuna == null ? kind.name().toLowerCase(Locale.ROOT)
                : "comuna " + Integer.valueOf(comuna);
        return new Area(code, name, name + " (" + where + ")", kind, comuna, near);
    }

    public enum Kind {
        BARRIO,
        SECTOR,
        CORREGIMIENTO
    }
}
