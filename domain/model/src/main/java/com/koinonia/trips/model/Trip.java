package com.koinonia.trips.model;

import com.koinonia.shared.PhoneNumber;
import com.koinonia.shared.WhatsAppGroup;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Someone takes others to an event of the church in their car. Where they meet and how to reach the driver is only for
 * those who were confirmed, and it is forgotten when the trip ends.
 *
 * @param driverId {@code null} when that person took their data away
 * @param endedWhy what the passengers read when it was cancelled; {@code null} otherwise
 */
public record Trip(UUID id, UUID driverId, Destination destination, Plan plan, Status status, String endedWhy,
                   Instant createdAt, Instant changedAt, int version) {
    public static final int MAX_OPEN = 5;
    public static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    /** After leaving, before everything is forgotten even if the driver says nothing. */
    static final Duration LASTS = Duration.ofHours(6);
    private static final Duration EARLIEST = Duration.ofHours(6);
    private static final int WHY_MIN = 5;
    private static final int WHY_MAX = 200;

    public static Trip publish(UUID driverId, Destination destination, Plan plan, Instant now) {
        return new Trip(UUID.randomUUID(), driverId, destination, plan.checked(destination, now), Status.OPEN, null,
                now, now, 1);
    }

    public Trip edit(Plan given, int taken, Instant now) {
        requireOpen();
        final Plan clean = given.checked(destination, now);
        if (clean.seats() < taken) {
            throw TripException.invalid("Cupos: ya confirmaste " + taken + ". Escribe ese número o uno mayor.");
        }
        return new Trip(id, driverId, destination, clean, status, null, createdAt, now, version + 1);
    }

    /** The church changed the event. */
    public Trip follow(Destination changed, Instant now) {
        return new Trip(id, driverId, changed, plan, status, endedWhy, createdAt, now, version + 1);
    }

    public Trip close(Instant now) {
        return end(Status.CLOSED, null, now);
    }

    public Trip cancel(String why, Instant now) {
        return end(Status.CANCELLED, Texts.required(why, WHY_MIN, WHY_MAX, "Motivo"), now);
    }

    public boolean isOpen() {
        return status == Status.OPEN;
    }

    public boolean isDrivenBy(UUID accountId) {
        return accountId.equals(driverId);
    }

    /** People may still ask for a place. */
    public boolean receives(Instant now) {
        return isOpen() && now.isBefore(leavesAt());
    }

    public boolean isOver(Instant now) {
        return now.isAfter(leavesAt().plus(LASTS));
    }

    public Instant leavesAt() {
        return plan.leavesAt().atZone(CHURCH).toInstant();
    }

    public LocalDate day() {
        return plan.leavesAt().toLocalDate();
    }

    private Trip end(Status after, String why, Instant now) {
        requireOpen();
        return new Trip(id, driverId, destination, plan.forgotten(), after, why, createdAt, now, version + 1);
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw TripException.changed();
        }
    }

    public enum Status {
        OPEN,
        CLOSED,
        CANCELLED
    }

    /** The event as it was the last time that someone looked. */
    public record Destination(UUID eventId, String title, Instant startsAt, Instant endsAt) {
    }

    /**
     * What the community reads is the sector, the hour, the seats and the note. The rest is for who was confirmed.
     *
     * @param leavesAt in the time of the church
     * @param seats    for others, without the driver
     * @param meeting  a public place, never a home; {@code null} once the trip ended
     * @param car      how to recognize it; {@code null} once the trip ended
     * @param phone    {@code null} when the driver does not share it
     * @param chat     WhatsApp group; {@code null} when there is none
     */
    public record Plan(String sector, LocalDateTime leavesAt, int seats, String note, String meeting, String car,
                       String phone, String chat) {
        private static final int SEATS_MAX = 7;
        private static final int SHORT_MIN = 3;
        private static final int SHORT_MAX = 80;
        private static final int LONG_MAX = 200;

        Plan checked(Destination destination, Instant now) {
            if (seats < 1 || seats > SEATS_MAX) {
                throw TripException.invalid("Cupos: escribe un número entre 1 y " + SEATS_MAX + ".");
            }
            if (leavesAt == null) {
                throw TripException.invalid("Hora de salida: elige el día y la hora.");
            }
            final Instant leaves = leavesAt.atZone(CHURCH).toInstant();
            if (!leaves.isAfter(now) || leaves.isBefore(destination.startsAt().minus(EARLIEST))
                    || leaves.isAfter(destination.endsAt())) {
                throw TripException.invalid("Hora de salida: elige una que no haya pasado, desde "
                        + EARLIEST.toHours() + " horas antes del encuentro y hasta que termine.");
            }
            return new Plan(Texts.required(sector, SHORT_MIN, SHORT_MAX, "Sector"), leavesAt, seats,
                    Texts.optional(note, LONG_MAX, "Nota"),
                    Texts.required(meeting, SHORT_MIN, LONG_MAX, "Punto de encuentro"),
                    Texts.required(car, SHORT_MIN, SHORT_MAX, "Cómo es el carro"), Texts.phone(phone),
                    WhatsAppGroup.isNone(chat) ? null : WhatsAppGroup.clean(chat)
                            .orElseThrow(() -> TripException.invalid(WhatsAppGroup.HELP)));
        }

        Plan forgotten() {
            return new Plan(sector, leavesAt, seats, null, null, null, null, null);
        }
    }

    static final class Texts {
        private Texts() {
        }

        static String required(String given, int min, int max, String name) {
            final String clean = given == null ? "" : given.strip();
            if (clean.length() < min || clean.length() > max) {
                throw TripException.invalid(name + ": escribe entre " + min + " y " + max + " caracteres.");
            }
            return clean;
        }

        static String optional(String given, int max, String name) {
            return given == null || given.isBlank() ? null : required(given, 1, max, name);
        }

        static String phone(String given) {
            return PhoneNumber.isNone(given) ? null
                    : PhoneNumber.clean(given).orElseThrow(() -> TripException.invalid(PhoneNumber.HELP));
        }
    }
}
