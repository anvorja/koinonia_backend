package com.koinonia.learning.model;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * What is taught, where and when, in the hours of the church. It may have several days between the first and the last.
 *
 * @param minors people under 18 may come, signed up by the adult who represents them
 */
public record WorkshopDetails(String title, String about, String place, LocalDateTime startsAt, LocalDateTime endsAt,
                              int capacity, boolean minors) {
    public static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    private static final int TEXT_MIN = 5;
    private static final int TITLE_MAX = 100;
    private static final int ABOUT_MIN = 10;
    private static final int ABOUT_MAX = 1000;
    private static final int PLACE_MAX = 120;
    private static final int CAPACITY_MAX = 300;
    private static final Duration LONGEST = Duration.ofDays(120);

    WorkshopDetails validate(Instant now) {
        final String cleanTitle = Texts.required(title, TEXT_MIN, TITLE_MAX, "Título");
        final String cleanAbout = Texts.required(about, ABOUT_MIN, ABOUT_MAX, "De qué se trata");
        final String cleanPlace = Texts.required(place, TEXT_MIN, PLACE_MAX, "Lugar");
        if (startsAt == null || endsAt == null) {
            throw LearningException.invalid("Elige cuándo empieza y cuándo termina.");
        }
        if (!startsAt.atZone(CHURCH).toInstant().isAfter(now)) {
            throw LearningException.invalid("Elige una fecha que no haya pasado.");
        }
        if (!endsAt.isAfter(startsAt) || Duration.between(startsAt, endsAt).compareTo(LONGEST) > 0) {
            throw LearningException.invalid("Debe terminar después de empezar, y durar máximo "
                    + LONGEST.toDays() + " días.");
        }
        if (capacity < 1 || capacity > CAPACITY_MAX) {
            throw LearningException.invalid("Escribe entre 1 y " + CAPACITY_MAX + " cupos.");
        }
        return new WorkshopDetails(cleanTitle, cleanAbout, cleanPlace, startsAt, endsAt, capacity, minors);
    }
}
