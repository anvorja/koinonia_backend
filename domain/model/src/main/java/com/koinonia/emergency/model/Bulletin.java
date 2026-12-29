package com.koinonia.emergency.model;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

/**
 * Something the community should know. What an authority said is never mixed with what the church says.
 *
 * @param source the authority; {@code null} when it is the church
 * @param link   where the authority said it; {@code null} without it
 */
public record Bulletin(UUID id, UUID emergencyId, String text, String source, String link, UUID by, Instant at) {
    private static final int TEXT_MIN = 5;
    private static final int TEXT_MAX = 600;
    private static final int SOURCE_MIN = 3;
    private static final int SOURCE_MAX = 80;
    private static final int LINK_MAX = 300;

    public static Bulletin write(UUID emergencyId, String text, boolean official, String source, String link, UUID by,
                                 Instant now) {
        return new Bulletin(UUID.randomUUID(), emergencyId, Texts.required(text, TEXT_MIN, TEXT_MAX, "Mensaje"),
                official ? Texts.required(source, SOURCE_MIN, SOURCE_MAX, "Entidad oficial") : null,
                official ? checked(Texts.optional(link, LINK_MAX, "Enlace")) : null, by, now);
    }

    public boolean isOfficial() {
        return source != null;
    }

    private static String checked(String link) {
        if (link == null) {
            return null;
        }
        try {
            final URI address = URI.create(link);
            if ("https".equalsIgnoreCase(address.getScheme()) && address.getHost() != null
                    && address.getUserInfo() == null) {
                return link;
            }
        } catch (IllegalArgumentException wrong) {
            throw EmergencyException.invalid("Enlace: revisa que esté completo.");
        }
        throw EmergencyException.invalid("Enlace: debe empezar por https://.");
    }
}
