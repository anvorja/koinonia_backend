package com.koinonia.emergency.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * How someone says they are, only if they want. An adult answers for the minors with them.
 *
 * @param needs  empty when they are well
 * @param people how many are there, counting who answers
 * @param place  where they are; {@code null} when they did not write it
 * @param helped someone went and finished
 */
public record Answer(UUID emergencyId, UUID accountId, Set<Need> needs, int people, String place, String note,
                     boolean helped, Instant at) {
    private static final int PEOPLE_MAX = 50;
    private static final int PLACE_MIN = 5;
    private static final int PLACE_MAX = 200;
    private static final int NOTE_MAX = 300;

    public Answer {
        needs = Set.copyOf(needs);
    }

    public static Answer well(UUID emergencyId, UUID accountId, int people, Instant now) {
        return new Answer(emergencyId, accountId, Set.of(), counted(people), null, null, false, now);
    }

    public static Answer needHelp(UUID emergencyId, UUID accountId, Set<Need> needs, int people, String place,
                                  String note, Instant now) {
        if (needs == null || needs.isEmpty()) {
            throw EmergencyException.invalid("Elige qué necesitas.");
        }
        final String where = Texts.optional(place, PLACE_MAX, "Dónde estás");
        return new Answer(emergencyId, accountId, needs, counted(people),
                where == null ? null : Texts.required(where, PLACE_MIN, PLACE_MAX, "Dónde estás"),
                Texts.optional(note, NOTE_MAX, "Algo más"), false, now);
    }

    public boolean isWell() {
        return needs.isEmpty();
    }

    public boolean waits() {
        return !isWell() && !helped;
    }

    public Answer attended() {
        return new Answer(emergencyId, accountId, needs, people, place, note, true, at);
    }

    private static int counted(int people) {
        if (people < 1 || people > PEOPLE_MAX) {
            throw EmergencyException.invalid("Cuántas personas están contigo: escribe un número entre 1 y "
                    + PEOPLE_MAX + ", contándote a ti.");
        }
        return people;
    }
}
