package com.koinonia.emergency.model;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Something serious for which the church organizes itself. It never replaces the authorities.
 *
 * @param closedZones where nobody is sent, for everyone to read; {@code null} when there is none
 * @param summary     only quantities; {@code null} until it is closed
 */
public record Emergency(UUID id, String title, String zone, String closedZones, UUID openedBy, Instant openedAt,
                        Instant closedAt, Summary summary, int version) {
    public static final int MAX_OPEN = 3;
    /** After closing it, what people wrote is erased. */
    public static final Duration KEPT = Duration.ofDays(30);
    private static final int TEXT_MIN = 3;
    private static final int TITLE_MAX = 80;
    private static final int ZONE_MAX = 160;
    private static final int CLOSED_MAX = 300;

    public static Emergency open(String title, String zone, String closedZones, UUID by, Instant now) {
        return new Emergency(UUID.randomUUID(), Texts.required(title, TEXT_MIN, TITLE_MAX, "Qué pasa"),
                Texts.required(zone, TEXT_MIN, ZONE_MAX, "Dónde"),
                Texts.optional(closedZones, CLOSED_MAX, "Zonas cerradas"), by, now, null, null, 1);
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public Emergency avoid(String zones, int seen) {
        requireOpen(seen);
        return new Emergency(id, title, zone, Texts.optional(zones, CLOSED_MAX, "Zonas cerradas"), openedBy, openedAt,
                null, null, version + 1);
    }

    public Emergency close(Summary result, int seen, Instant now) {
        requireOpen(seen);
        return new Emergency(id, title, zone, closedZones, openedBy, openedAt, now, result, version + 1);
    }

    private void requireOpen(int seen) {
        if (!isOpen() || seen != version) {
            throw EmergencyException.changed();
        }
    }

    /**
     * What stays for ever, without names nor places.
     *
     * @param people how many were with those who answered, counting them
     */
    public record Summary(int safe, int asked, int helped, int people, int offers) {
    }
}
