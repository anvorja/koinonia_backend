package com.koinonia.sharing.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Something that its owner lends, such as a tool.
 *
 * @param reason why it was not accepted; {@code null} otherwise
 */
public record Thing(UUID id, UUID ownerId, String title, String details, String conditions, Status status,
                    String reason, Instant createdAt, Instant changedAt, int version) {

    public static Thing offer(UUID owner, String title, String details, String conditions, Instant now) {
        return new Thing(UUID.randomUUID(), owner, Words.title(title, "Qué prestas"),
                Words.optional(details, "Detalles"), conditions(conditions), Status.WAITING, null, now, now, 1);
    }

    /** The office reads it again, because the community will. */
    public Thing change(String newTitle, String newDetails, String newConditions, Instant now) {
        require(status != Status.WITHDRAWN);
        return new Thing(id, ownerId, Words.title(newTitle, "Qué prestas"), Words.optional(newDetails, "Detalles"),
                conditions(newConditions), Status.WAITING, null, createdAt, now, version + 1);
    }

    public Thing publish(Instant now) {
        require(status == Status.WAITING);
        return with(Status.AVAILABLE, null, now);
    }

    public Thing reject(String why, Instant now) {
        require(status == Status.WAITING || status == Status.AVAILABLE);
        return with(Status.RETURNED, Words.required(why, Words.TEXT_MAX, "Motivo"), now);
    }

    /** It stays only until it comes back to its owner. */
    public Thing withdraw(Instant now) {
        return with(Status.WITHDRAWN, null, now);
    }

    public boolean isAvailable() {
        return status == Status.AVAILABLE;
    }

    private Thing with(Status next, String why, Instant now) {
        return new Thing(id, ownerId, title, details, conditions, next, why, createdAt, now, version + 1);
    }

    private static String conditions(String given) {
        return Words.required(given, Words.TEXT_MAX, "Condiciones");
    }

    private static void require(boolean allowed) {
        if (!allowed) {
            throw SharingException.changed();
        }
    }

    public enum Status {
        WAITING,
        AVAILABLE,
        RETURNED,
        WITHDRAWN
    }
}
