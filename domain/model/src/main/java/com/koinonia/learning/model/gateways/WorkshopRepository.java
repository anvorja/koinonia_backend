package com.koinonia.learning.model.gateways;

import com.koinonia.learning.model.Seat;
import com.koinonia.learning.model.Workshop;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkshopRepository {
    void add(Workshop workshop);

    /** @return {@code false} when it changed after the previous version */
    boolean update(Workshop workshop);

    Optional<Workshop> find(UUID id);

    /** Nobody else changes it, nor its seats, until the transaction ends. */
    Optional<Workshop> findForChange(UUID id);

    /** Those that wait or were published, and did not end. The nearest first. */
    List<Workshop> findCurrent(Instant now);

    /** The newest first. */
    List<Workshop> findByHost(UUID hostId);

    /** In the order in which they signed up. */
    List<Seat> findSeats(UUID workshopId);

    /** Workshops where this person signed up, or signed a minor up. */
    List<UUID> findWorkshopsOf(UUID accountId);

    void add(Seat seat);

    void removeSeat(UUID id);

    /** With its seats and its trace. */
    void delete(UUID id);

    /** Those that ended before leave only quantities by month. @return how many */
    int forgetBefore(Instant limit);
}
