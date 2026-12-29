package com.koinonia.trips.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone who wants to go in a trip. Only that person and the driver read it.
 *
 * @param places how many go: the person and, for example, their children
 * @param phone  only for the driver, once confirmed; {@code null} when the person does not share it
 */
public record Seat(UUID tripId, UUID accountId, int places, Status status, String phone, String message,
                   Instant changedAt) {
    private static final int PLACES_MAX = 4;
    private static final int MESSAGE_MAX = 200;

    public static Seat ask(UUID tripId, UUID accountId, int places, String phone, String message, Instant now) {
        if (places < 1 || places > PLACES_MAX) {
            throw TripException.invalid("Cupos que necesitas: escribe un número entre 1 y " + PLACES_MAX + ".");
        }
        return new Seat(tripId, accountId, places, Status.ASKED, Trip.Texts.phone(phone),
                Trip.Texts.optional(message, MESSAGE_MAX, "Mensaje"), now);
    }

    public Seat answer(boolean accepted, Instant now) {
        if (status != Status.ASKED) {
            throw TripException.changed();
        }
        return accepted ? new Seat(tripId, accountId, places, Status.CONFIRMED, phone, message, now) : decline(now);
    }

    public Seat dismiss(Instant now) {
        if (!isConfirmed()) {
            throw TripException.changed();
        }
        return decline(now);
    }

    public boolean isConfirmed() {
        return status == Status.CONFIRMED;
    }

    private Seat decline(Instant now) {
        return new Seat(tripId, accountId, places, Status.DECLINED, null, null, now);
    }

    public enum Status {
        ASKED,
        CONFIRMED,
        DECLINED
    }
}
