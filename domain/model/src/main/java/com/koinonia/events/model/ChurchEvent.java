package com.koinonia.events.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Published event of the church agenda. The place is always institutional, never a private address. */
public record ChurchEvent(UUID id, String title, String description, Instant startsAt, Instant endsAt, String place,
                          EventAudience audience) {
    public ChurchEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(audience, "audience");
    }
}
