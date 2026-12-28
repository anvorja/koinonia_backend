package com.koinonia.events.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Event of the church agenda. The place is always institutional, never a private address.
 *
 * @param version grows with each change, so nobody overwrites what they did not see
 */
public record ChurchEvent(UUID id, EventDetails details, EventStatus status, int version) {
    public ChurchEvent {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(details, "details");
        Objects.requireNonNull(status, "status");
    }

    public static ChurchEvent draft(EventDetails details) {
        return new ChurchEvent(UUID.randomUUID(), details.validate(), EventStatus.DRAFT, 1);
    }

    public Instant startsAt() {
        return details.startsAt().atZone(EventDetails.CHURCH_ZONE).toInstant();
    }

    public Instant endsAt() {
        return details.endsAt().atZone(EventDetails.CHURCH_ZONE).toInstant();
    }

    public ChurchEvent edit(EventDetails changed, Instant now) {
        if (status == EventStatus.CANCELLED) {
            throw EventException.notAllowedNow("Está cancelado. Publícalo de nuevo para cambiarlo.");
        }
        final ChurchEvent next = new ChurchEvent(id, changed.validate(), status, version + 1);
        return status == EventStatus.PUBLISHED ? next.requireNotEnded(now) : next;
    }

    public ChurchEvent publish(Instant now) {
        if (status == EventStatus.PUBLISHED) {
            throw EventException.notAllowedNow("Ya está publicado. Actualiza la página.");
        }
        return new ChurchEvent(id, details, EventStatus.PUBLISHED, version + 1).requireNotEnded(now);
    }

    public ChurchEvent cancel() {
        if (status != EventStatus.PUBLISHED) {
            throw EventException.notAllowedNow("Solo se cancela lo que está publicado.");
        }
        return new ChurchEvent(id, details, EventStatus.CANCELLED, version + 1);
    }

    /** Only before it starts. */
    public boolean takesSignUps(Instant now) {
        return status == EventStatus.PUBLISHED && details.signUp() && startsAt().isAfter(now);
    }

    /** Whoever planned to come has to know. */
    public boolean changesPlansOf(ChurchEvent before) {
        return status != before.status || !startsAt().equals(before.startsAt())
                || !Objects.equals(details.place(), before.details.place());
    }

    /** @return {@code null} when anyone fits */
    public Integer spots(int taken) {
        return details.capacity() == null ? null : Math.max(0, details.capacity() - taken);
    }

    /** What people already saw is cancelled, never erased. */
    public void requireDraft() {
        if (status != EventStatus.DRAFT) {
            throw EventException.notAllowedNow("Solo se borran los borradores. Cancélalo para avisar a la gente.");
        }
    }

    private ChurchEvent requireNotEnded(Instant now) {
        if (!endsAt().isAfter(now)) {
            throw EventException.alreadyEnded();
        }
        return this;
    }
}
