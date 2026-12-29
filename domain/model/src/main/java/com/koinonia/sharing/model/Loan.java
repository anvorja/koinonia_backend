package com.koinonia.sharing.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Someone asks for a thing for some days. Only that person and its owner read it.
 *
 * @param ownerSaid     the owner confirmed the step that both have to confirm: that it was handed over or, once lent,
 *                      that it came back
 * @param borrowerSaid  the same, from who asked for it
 * @param borrowerPhone {@code null} when it is not shared, and once it ends
 * @param ownerPhone    {@code null} when it is not shared, and once it ends
 * @param forget        one of them withdrew the consent, so it is deleted as soon as it ends
 */
public record Loan(UUID id, UUID thingId, UUID borrowerId, LocalDate firstDay, LocalDate lastDay, String message,
                   Status status, boolean ownerSaid, boolean borrowerSaid, String borrowerPhone, String ownerPhone,
                   boolean forget, Instant createdAt, Instant changedAt, int version) {
    public static final ZoneId CHURCH = ZoneId.of("America/Bogota");
    private static final int MAX_DAYS = 30;
    private static final int MAX_AHEAD = 90;

    public static Loan ask(UUID thing, UUID borrower, LocalDate first, LocalDate last, String message, String phone,
                           Instant now) {
        final LocalDate today = LocalDate.ofInstant(now, CHURCH);
        if (first == null || first.isBefore(today) || first.isAfter(today.plusDays(MAX_AHEAD))) {
            throw SharingException.invalid("Desde: elige un día desde hoy y hasta en " + MAX_AHEAD + " días.");
        }
        if (last == null || last.isBefore(first) || last.isAfter(first.plusDays(MAX_DAYS))) {
            throw SharingException.invalid("Hasta: elige un día desde el primero y hasta " + MAX_DAYS
                    + " días después.");
        }
        return new Loan(UUID.randomUUID(), thing, borrower, first, last, Words.optional(message, "Mensaje"),
                Status.ASKED, false, false, Words.phone(phone), null, false, now, now, 1);
    }

    public Loan accept(String phone, Instant now) {
        if (status != Status.ASKED || lastDay.isBefore(LocalDate.ofInstant(now, CHURCH))) {
            throw SharingException.changed();
        }
        return new Loan(id, thingId, borrowerId, firstDay, lastDay, message, Status.ACCEPTED, false, false,
                borrowerPhone, Words.phone(phone), forget, createdAt, now, version + 1);
    }

    public Loan decline(Instant now) {
        if (status != Status.ASKED) {
            throw SharingException.changed();
        }
        return end(Status.DECLINED, now);
    }

    public Loan cancel(Instant now) {
        if (isOut()) {
            throw SharingException.stillOut();
        }
        if (!isOpen()) {
            throw SharingException.changed();
        }
        return end(Status.CANCELLED, now);
    }

    /** Each of them says it, and only then it counts: first that it was handed over, and then that it came back. */
    public Loan confirm(UUID who, Instant now) {
        final boolean borrower = who.equals(borrowerId);
        if (status != Status.ACCEPTED && status != Status.LENT || (borrower ? borrowerSaid : ownerSaid)) {
            throw SharingException.changed();
        }
        if (status == Status.ACCEPTED && firstDay.isAfter(LocalDate.ofInstant(now, CHURCH))) {
            throw SharingException.invalid("Todavía no es el día del préstamo.");
        }
        if (borrower ? !ownerSaid : !borrowerSaid) {
            return new Loan(id, thingId, borrowerId, firstDay, lastDay, message, status, !borrower, borrower,
                    borrowerPhone, ownerPhone, forget, createdAt, now, version + 1);
        }
        return status == Status.LENT ? end(Status.BACK, now)
                : new Loan(id, thingId, borrowerId, firstDay, lastDay, message, Status.LENT, false, false,
                borrowerPhone, ownerPhone, forget, createdAt, now, version + 1);
    }

    /** A pastor talked with both, and it ends here. */
    public Loan settle(Instant now) {
        if (!isOut()) {
            throw SharingException.changed();
        }
        return end(Status.BACK, now);
    }

    /** Without what this person wrote or shared. */
    public Loan forgetting(UUID who, Instant now) {
        final boolean borrower = who.equals(borrowerId);
        return new Loan(id, thingId, borrowerId, firstDay, lastDay, borrower ? null : message, status, ownerSaid,
                borrowerSaid, borrower ? null : borrowerPhone, borrower ? ownerPhone : null, true, createdAt, now,
                version + 1);
    }

    /** At least one of them says that it is not with its owner. */
    public boolean isOut() {
        return status == Status.LENT || status == Status.ACCEPTED && (ownerSaid || borrowerSaid);
    }

    public boolean isOpen() {
        return status == Status.ASKED || takesDays();
    }

    public boolean takesDays() {
        return status == Status.ACCEPTED || status == Status.LENT;
    }

    /** What did not come back in time takes the days until it does. */
    public boolean overlaps(LocalDate first, LocalDate last, LocalDate today) {
        final LocalDate until = isOut() && lastDay.isBefore(today) ? today : lastDay;
        return !firstDay.isAfter(last) && !until.isBefore(first);
    }

    private Loan end(Status next, Instant now) {
        return new Loan(id, thingId, borrowerId, firstDay, lastDay, message, next, false, false, null, null, forget,
                createdAt, now, version + 1);
    }

    @Override
    public String toString() {
        return "Loan[" + id + "]";
    }

    public enum Status {
        ASKED,
        ACCEPTED,
        DECLINED,
        CANCELLED,
        LENT,
        BACK
    }
}
