package com.koinonia.trips.model.gateways;

import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripEvent;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TripRepository {
    Optional<Trip> find(UUID id);

    /** Nobody else changes it or who goes in it until the current transaction ends. */
    Optional<Trip> findForChange(UUID id);

    List<Trip> findAll(Collection<UUID> ids);

    /** Those that leave first come first. */
    List<Trip> findOpen();

    /** Also those that ended. */
    List<Trip> findByDriver(UUID driverId);

    void add(Trip trip);

    /** @return false, without changing anything, when someone else changed it first */
    boolean update(Trip trip);

    /** Their trips stay, so the passengers read what happened. */
    void forgetDriver(UUID accountId);

    /** With everyone who asked to go. */
    int deleteEndedBefore(Instant when);

    void log(TripEvent event);
}
