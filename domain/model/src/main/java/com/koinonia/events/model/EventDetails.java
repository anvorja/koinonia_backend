package com.koinonia.events.model;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;

/**
 * What the church says about an event. The hours are always those of the church, wherever the person is.
 *
 * @param signUp   people may sign up. When it closes, those who already did keep their place
 * @param capacity {@code null} when anyone fits
 */
public record EventDetails(String title, String description, String place, LocalDateTime startsAt,
                           LocalDateTime endsAt, EventAudience audience, boolean signUp, Integer capacity) {
    public static final ZoneId CHURCH_ZONE = ZoneId.of("America/Bogota");
    static final int TITLE_MAX = 100;
    static final int PLACE_MAX = 120;
    static final int DESCRIPTION_MAX = 600;
    static final int CAPACITY_MAX = 5000;
    private static final Duration LONGEST = Duration.ofDays(15);

    /** Nobody has to sign up. */
    public EventDetails(String title, String description, String place, LocalDateTime startsAt, LocalDateTime endsAt,
                        EventAudience audience) {
        this(title, description, place, startsAt, endsAt, audience, false, null);
    }

    /** The same, tidy and complete, or an explanation of what is missing. */
    public EventDetails validate() {
        final String cleanTitle = clean(title);
        if (cleanTitle == null || cleanTitle.length() > TITLE_MAX) {
            throw EventException.invalid("Escribe un título de máximo " + TITLE_MAX + " letras.");
        }
        final String cleanPlace = clean(place);
        if (cleanPlace != null && cleanPlace.length() > PLACE_MAX) {
            throw EventException.invalid("Escribe un lugar de máximo " + PLACE_MAX + " letras.");
        }
        final String cleanDescription = description == null || description.isBlank() ? null : description.strip();
        if (cleanDescription != null && cleanDescription.length() > DESCRIPTION_MAX) {
            throw EventException.invalid("Escribe una descripción de máximo " + DESCRIPTION_MAX + " letras.");
        }
        if (startsAt == null || endsAt == null) {
            throw EventException.invalid("Elige el día, la hora en que empieza y la hora en que termina.");
        }
        if (!endsAt.isAfter(startsAt)) {
            throw EventException.invalid("Debe terminar después de empezar. Si termina otro día, elige ese día.");
        }
        if (Duration.between(startsAt, endsAt).compareTo(LONGEST) > 0) {
            throw EventException.invalid("Un encuentro dura máximo 15 días. Revisa las fechas.");
        }
        if (audience == null) {
            throw EventException.invalid("Elige quién puede verlo.");
        }
        if (signUp && capacity != null && (capacity < 1 || capacity > CAPACITY_MAX)) {
            throw EventException.invalid("Escribe entre 1 y " + CAPACITY_MAX + " cupos, o déjalo vacío.");
        }
        return new EventDetails(cleanTitle, cleanDescription, cleanPlace, startsAt, endsAt, audience, signUp,
                signUp ? capacity : null);
    }

    public EventDetails weeksLater(int weeks) {
        return new EventDetails(title, description, place, startsAt.plusWeeks(weeks), endsAt.plusWeeks(weeks),
                Objects.requireNonNull(audience), signUp, capacity);
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip().replaceAll("\\s+", " ");
    }
}
