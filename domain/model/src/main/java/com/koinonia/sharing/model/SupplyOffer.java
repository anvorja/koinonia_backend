package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * What someone says they will bring. The inventory only changes when it arrives and someone counts it.
 *
 * @param lotId  where it was counted; {@code null} until then
 * @param reason why it was not accepted; {@code null} otherwise
 */
public record SupplyOffer(UUID id, UUID giverId, Supply supply, int quantity, Status status, UUID lotId, String reason,
                          Instant createdAt, Instant changedAt, int version) {

    /** @param fit of a medicine: closed, in its box, without special control and out of the fridge */
    public static SupplyOffer make(UUID giver, Supply supply, int quantity, boolean fit, Instant now) {
        if (supply.isMedicine() && !fit) {
            throw SharingException.notFit();
        }
        return new SupplyOffer(UUID.randomUUID(), giver, supply, Supply.some(quantity), Status.EXPECTED, null, null,
                now, now, 1);
    }

    public SupplyOffer receive(UUID lot, Instant now) {
        return with(Status.RECEIVED, lot, null, now);
    }

    public SupplyOffer decline(String why, Instant now) {
        return with(Status.DECLINED, null, Words.required(why, Words.TEXT_MAX, "Motivo"), now);
    }

    public boolean isExpected() {
        return status == Status.EXPECTED;
    }

    private SupplyOffer with(Status next, UUID lot, String why, Instant now) {
        if (!isExpected()) {
            throw SharingException.changed();
        }
        return new SupplyOffer(id, giverId, supply, quantity, next, lot, why, createdAt, now, version + 1);
    }

    public enum Status {
        EXPECTED,
        RECEIVED,
        DECLINED
    }
}
