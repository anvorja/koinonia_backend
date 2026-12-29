package com.koinonia.sharing.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Some of the same thing, with the same date, at the church.
 *
 * @param expiresOn    the last day it is good; {@code null} when it has none
 * @param prescription it is handed only to who shows one
 * @param checkedBy    of a medicine; {@code null} until someone of the health field looks at it
 * @param warned       the church was told that it expires soon
 */
public record Lot(UUID id, Supply supply, int quantity, LocalDate expiresOn, boolean prescription, UUID checkedBy,
                  boolean warned, Instant createdAt, Instant changedAt, int version) {

    /** @param fit of a medicine: closed, in its box, without special control and out of the fridge */
    public static Lot receive(Supply supply, int quantity, LocalDate expiresOn, boolean prescription, boolean fit,
                              LocalDate today, Instant now) {
        if (expiresOn == null && supply.category().needsDate()) {
            throw SharingException.invalid("Fecha de vencimiento: escribe la del empaque.");
        }
        if (expiresOn != null && expiresOn.isBefore(today)) {
            throw SharingException.invalid("Ya venció. No se puede recibir.");
        }
        if (supply.isMedicine() && !fit) {
            throw SharingException.notFit();
        }
        return new Lot(UUID.randomUUID(), supply, Supply.some(quantity), expiresOn,
                supply.isMedicine() && prescription, null, false, now, now, 1);
    }

    /** More of the same. A medicine is never mixed with another that someone already checked. */
    public Lot add(int more, Instant now) {
        return with(Supply.some(more) + quantity, prescription, checkedBy, warned, now);
    }

    /** It goes to someone. */
    public Lot take(int some, LocalDate today, Instant now) {
        if (Supply.some(some) > quantity) {
            throw SharingException.notEnough(supply.describe(quantity));
        }
        if (needsCheck()) {
            throw SharingException.notChecked();
        }
        if (isExpired(today)) {
            throw SharingException.expired();
        }
        return with(quantity - some, prescription, checkedBy, warned, now);
    }

    /** What was found on the shelf, or what is left after throwing some away. */
    public Lot count(int found, Instant now) {
        if (found < 0 || found > Supply.MOST) {
            throw SharingException.invalid("Cantidad: escribe un número entre 0 y " + Supply.MOST + ".");
        }
        return with(found, prescription, checkedBy, warned, now);
    }

    /** @param needsPrescription who checks it knows better than who received it */
    public Lot check(UUID checker, boolean needsPrescription, LocalDate today, Instant now) {
        if (!needsCheck()) {
            throw SharingException.changed();
        }
        if (isExpired(today)) {
            throw SharingException.expired();
        }
        return with(quantity, prescription || needsPrescription, checker, warned, now);
    }

    public Lot warn(Instant now) {
        return with(quantity, prescription, checkedBy, true, now);
    }

    public boolean needsCheck() {
        return supply.isMedicine() && checkedBy == null;
    }

    public boolean isExpired(LocalDate today) {
        return expiresOn != null && expiresOn.isBefore(today);
    }

    private Lot with(int left, boolean needsPrescription, UUID checker, boolean told, Instant now) {
        return new Lot(id, supply, left, expiresOn, needsPrescription, checker, told, createdAt, now, version + 1);
    }
}
