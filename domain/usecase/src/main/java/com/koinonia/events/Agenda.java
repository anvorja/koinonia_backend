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

    /**
     * What each person reads in the agenda.
     *
     * @param community also what is only for the community
     */
    List<Announcement> announced(boolean community);

    /** @param place and about, {@code null} when nobody wrote them */
    record Announcement(String title, Instant startsAt, String place, String about) {
    }

    record Meeting(UUID id, String title, Instant startsAt, Instant endsAt) {
    }
}
