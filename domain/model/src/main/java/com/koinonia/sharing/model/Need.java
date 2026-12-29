package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * What someone asks for. Only that person and the office read it.
 *
 * @param giftId what the person chose or, once assigned, what they receive; {@code null} without one
 * @param deliveryId what was prepared from the inventory; {@code null} without it
 * @param reason why the church cannot help; {@code null} otherwise
 */
public record Need(UUID id, UUID accountId, UUID giftId, UUID deliveryId, String what, boolean medicine, Status status,
                   String reason, Instant createdAt, Instant changedAt, int version) {

    public static Need ask(UUID account, UUID gift, String what, boolean medicine, Instant now) {
        return new Need(UUID.randomUUID(), account, gift, null,
                Words.required(what, Words.TEXT_MAX, "Qué necesitas"), medicine, Status.WAITING, null, now, now, 1);
    }

    public Need assign(Gift gift, Instant now) {
        require(Status.WAITING);
        if (gift.isMedicine() && !medicine) {
            throw SharingException.invalid("Esta persona no pidió una medicina.");
        }
        if (accountId.equals(gift.giverId())) {
            throw SharingException.invalid("Esa donación es de la misma persona.");
        }
        return with(gift.id(), null, Status.ASSIGNED, null, now);
    }

    /** Something of the inventory waits for this person. */
    public Need prepare(Delivery delivery, Instant now) {
        require(Status.WAITING);
        if (delivery.hasMedicines() && !medicine) {
            throw SharingException.invalid("Esta persona no pidió una medicina.");
        }
        return with(null, delivery.id(), Status.ASSIGNED, null, now);
    }

    /** Back to wait for something else. */
    public Need release(Instant now) {
        require(Status.ASSIGNED);
        return with(null, null, Status.WAITING, null, now);
    }

    public Need hand(Instant now) {
        require(Status.ASSIGNED);
        return with(giftId, deliveryId, Status.HANDED, null, now);
    }

    public Need confirm(Instant now) {
        require(Status.HANDED);
        return with(giftId, deliveryId, Status.CONFIRMED, null, now);
    }

    public Need decline(String why, Instant now) {
        require(Status.WAITING);
        return with(null, null, Status.DECLINED, Words.required(why, Words.TEXT_MAX, "Respuesta"), now);
    }

    public boolean isOpen() {
        return status == Status.WAITING || status == Status.ASSIGNED;
    }

    private Need with(UUID gift, UUID delivery, Status next, String why, Instant now) {
        return new Need(id, accountId, gift, delivery, what, medicine, next, why, createdAt, now, version + 1);
    }

    private void require(Status expected) {
        if (status != expected) {
            throw SharingException.changed();
        }
    }

    @Override
    public String toString() {
        return "Need[" + id + "]";
    }

    public enum Status {
        WAITING,
        ASSIGNED,
        /** The office says that it was handed over, and the person has not confirmed it. */
        HANDED,
        CONFIRMED,
        DECLINED
    }
}
