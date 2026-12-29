package com.koinonia.emergency.model;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** What someone puts at the service of others while the emergency lasts. */
public record Offer(UUID emergencyId, UUID accountId, Set<Aid> aids, String details, Instant at) {
    private static final int DETAILS_MAX = 300;

    public Offer {
        aids = Set.copyOf(aids);
    }

    public static Offer give(UUID emergencyId, UUID accountId, Set<Aid> aids, String details, Instant now) {
        if (aids == null || aids.isEmpty()) {
            throw EmergencyException.invalid("Elige en qué puedes ayudar.");
        }
        return new Offer(emergencyId, accountId, aids, Texts.optional(details, DETAILS_MAX, "Detalles"), now);
    }
}
