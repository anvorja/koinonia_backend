package com.koinonia.market.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Someone wants a job. Only who published it reads it.
 *
 * @param phone whether they share it; the number is never kept here
 * @param reply what who published it wrote back, if anything
 */
public record Application(UUID id, UUID adId, UUID accountId, String message, boolean phone, Status status,
                          String reply, Instant createdAt) {
    public static final int MAX_OPEN = 10;
    private static final int MESSAGE_MIN = 10;
    private static final int MESSAGE_MAX = 1000;
    private static final int REPLY_MIN = 5;
    private static final int REPLY_MAX = 300;

    public static Application send(UUID ad, UUID account, String message, boolean phone, Instant now) {
        return new Application(UUID.randomUUID(), ad, account,
                Texts.required(message, MESSAGE_MIN, MESSAGE_MAX, "Tu mensaje"), phone, Status.SENT, null, now);
    }

    /** Whoever does not go on stops sharing their phone. */
    public Application answer(boolean chosen, String text) {
        if (status == Status.DECLINED || chosen && status == Status.CHOSEN) {
            throw MarketException.changed();
        }
        return new Application(id, adId, accountId, message, phone && chosen, chosen ? Status.CHOSEN : Status.DECLINED,
                Texts.optional(text, REPLY_MIN, REPLY_MAX, "Tu respuesta"), createdAt);
    }

    @Override
    public String toString() {
        return "Application[hidden]";
    }

    public enum Status {
        SENT,
        /** Who published the job wants to go on with this person. */
        CHOSEN,
        DECLINED
    }
}
