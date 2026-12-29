package com.koinonia.trips.model.gateways;

import com.koinonia.trips.model.Seat;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeatRepository {
    Optional<Seat> find(UUID tripId, UUID accountId);

    /** Without those that were declined, oldest first. */
    List<Seat> findIn(Collection<UUID> tripIds);

    List<Seat> findByAccount(UUID accountId);

    void save(Seat seat);

    void delete(UUID tripId, UUID accountId);

    /** Phones and messages, when the trip ends. */
    void forgetTexts(UUID tripId);
}
