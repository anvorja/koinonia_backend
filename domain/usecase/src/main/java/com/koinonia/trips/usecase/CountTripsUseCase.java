package com.koinonia.trips.usecase;

import com.koinonia.trips.TripFigures;
import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.gateways.SeatRepository;
import com.koinonia.trips.model.gateways.TripRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class CountTripsUseCase implements TripFigures {
    private final EnterTripUseCase enter;
    private final TripRepository trips;
    private final SeatRepository seats;
    private final Clock clock;

    public CountTripsUseCase(EnterTripUseCase enter, TripRepository trips, SeatRepository seats, Clock clock) {
        this.enter = enter;
        this.trips = trips;
        this.seats = seats;
        this.clock = clock;
    }

    @Override
    public Count upcoming() {
        final Instant now = clock.instant();
        final List<Trip> leaving = trips.findOpen().stream()
                .filter(each -> each.receives(now) && enter.isDriven(each)).toList();
        final List<Seat> given = seats.findIn(leaving.stream().map(Trip::id).toList());
        final Map<UUID, List<Seat>> byTrip = given.stream().collect(Collectors.groupingBy(Seat::tripId));
        return new Count(leaving.size(),
                leaving.stream().mapToInt(each -> Math.max(0, each.plan().seats()
                        - TakeTripUseCase.taken(byTrip.getOrDefault(each.id(), List.of())))).sum(),
                given.stream().filter(each -> each.status() == Seat.Status.ASKED).mapToInt(Seat::places).sum());
    }
}
