package com.koinonia.events;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the events module: what the church will do, for who organizes something around it. */
public interface Agenda {
    /** Soonest first. */
    List<Meeting> upcoming();

    /** Empty when it was cancelled, ended or is not published. */
    Optional<Meeting> find(UUID eventId);

    record Meeting(UUID id, String title, Instant startsAt, Instant endsAt) {
    }
}
