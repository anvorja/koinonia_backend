package com.koinonia.sharing.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Something that a person gives away through the church. Who receives it never appears here, nor who gave it anywhere
 * else.
 *
 * @param medicine {@code null} for anything else
 * @param atChurch it is already at the church
 * @param reason   why it was not accepted; {@code null} otherwise
 */
public record Gift(UUID id, UUID giverId, String title, String details, Medicine medicine, Status status,
                   boolean atChurch, String reason, Instant createdAt, Instant changedAt, int version) {

    public static Gift offer(UUID giver, String title, String details, Medicine medicine, LocalDate today,
                             Instant now) {
        if (medicine != null && !medicine.isGoodOn(today)) {
            throw SharingException.invalid("Fecha de vencimiento: escribe la del empaque. No recibimos medicinas "
                    + "vencidas.");
        }
        return new Gift(UUID.randomUUID(), giver, Words.title(title, "Qué donas"),
                Words.optional(details, "Detalles"), medicine, Status.WAITING, false, null, now, now, 1);
    }

    public Gift publish(Instant now) {
        require(status == Status.WAITING);
        return with(medicine, Status.AVAILABLE, atChurch, null, now);
    }

    /** The office, or who checks medicines, does not accept it. */
    public Gift reject(String why, Instant now) {
        require(status != Status.RETURNED && status != Status.HANDED);
        return with(medicine, Status.RETURNED, false, Words.required(why, Words.TEXT_MAX, "Motivo"), now);
    }

    public Gift assign(Instant now) {
        require(status == Status.AVAILABLE);
        return with(medicine, Status.ASSIGNED, atChurch, null, now);
    }

    public Gift release(Instant now) {
        require(status == Status.ASSIGNED);
        return with(medicine, Status.AVAILABLE, atChurch, null, now);
    }

    public Gift arrive(Instant now) {
        require(!atChurch && (status == Status.AVAILABLE || status == Status.ASSIGNED));
        return with(medicine, status, true, null, now);
    }

    /** @param prescription who checks it knows better than who gave it */
    public Gift check(UUID checker, boolean prescription, LocalDate today, Instant now) {
        require(needsCheck());
        if (checker.equals(giverId)) {
            throw SharingException.someoneElse();
        }
        if (!medicine.isGoodOn(today)) {
            throw SharingException.expired();
        }
        return with(new Medicine(medicine.expiresOn(), medicine.prescription() || prescription, checker), status,
                true, null, now);
    }

    /** @param prescriptionSeen the office looked at it, and keeps no copy */
    public Gift hand(boolean prescriptionSeen, LocalDate today, Instant now) {
        require(status == Status.ASSIGNED && atChurch);
        if (medicine != null) {
            if (medicine.checkedBy() == null) {
                throw SharingException.notChecked();
            }
            if (!medicine.isGoodOn(today)) {
                throw SharingException.expired();
            }
            if (medicine.prescription() && !prescriptionSeen) {
                throw SharingException.prescriptionNeeded();
            }
        }
        return with(medicine, Status.HANDED, true, null, now);
    }

    public boolean isMedicine() {
        return medicine != null;
    }

    public boolean needsCheck() {
        return medicine != null && medicine.checkedBy() == null && atChurch
                && (status == Status.AVAILABLE || status == Status.ASSIGNED);
    }

    /** Whoever needs it may come for it. */
    public boolean isReady() {
        return status == Status.ASSIGNED && atChurch && !needsCheck();
    }

    private Gift with(Medicine kept, Status next, boolean here, String why, Instant now) {
        return new Gift(id, giverId, title, details, kept, next, here, why, createdAt, now, version + 1);
    }

    private static void require(boolean allowed) {
        if (!allowed) {
            throw SharingException.changed();
        }
    }

    public enum Status {
        /** The office has not read it yet. */
        WAITING,
        AVAILABLE,
        RETURNED,
        /** The church chose who receives it. */
        ASSIGNED,
        HANDED
    }

    /**
     * @param expiresOn    the last day it is good
     * @param prescription it is handed only to who shows one
     * @param checkedBy    {@code null} until someone of the health field looks at it
     */
    public record Medicine(LocalDate expiresOn, boolean prescription, UUID checkedBy) {
        /**
         * @param fit who gives it says that it is closed, in its box, without special control and needs no fridge
         */
        public static Medicine offered(LocalDate expiresOn, boolean prescription, boolean fit) {
            if (!fit) {
                throw SharingException.invalid("Solo recibimos medicinas cerradas, en su empaque, que no sean de "
                        + "control especial ni necesiten nevera. Confírmalo para continuar.");
            }
            return new Medicine(expiresOn, prescription, null);
        }

        boolean isGoodOn(LocalDate day) {
            return expiresOn != null && !expiresOn.isBefore(day);
        }
    }
}
