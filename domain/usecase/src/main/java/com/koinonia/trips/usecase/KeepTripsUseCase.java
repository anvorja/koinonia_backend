package com.koinonia.trips.usecase;

import com.koinonia.events.Agenda;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripEvent;
import com.koinonia.trips.model.gateways.SeatRepository;
import com.koinonia.trips.model.gateways.TripRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Trips follow what happens around them, and what they say about people does not outlive them. */
public class KeepTripsUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(30);
    private static final String NO_DRIVER = "Quien conducía ya no puede llevarte.";
    private static final String NO_EVENT = "El encuentro se canceló.";

    private final EnterTripUseCase enter;
    private final TakeTripUseCase take;
    private final Agenda agenda;
    private final TripRepository trips;
    private final SeatRepository seats;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public KeepTripsUseCase(EnterTripUseCase enter, TakeTripUseCase take, Agenda agenda, TripRepository trips,
                            SeatRepository seats, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.take = take;
        this.agenda = agenda;
        this.trips = trips;
        this.seats = seats;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Runs in the transaction that withdraws the consent. */
    @Override
    public void erase(UUID accountId) {
        seats.findByAccount(accountId).stream().map(Seat::tripId).sorted().forEach(id -> {
            take.leave(accountId, id);
            seats.delete(id, accountId);
        });
        trips.findByDriver(accountId).stream().map(Trip::id).sorted()
                .flatMap(id -> trips.findForChange(id).stream()).filter(Trip::isOpen)
                .forEach(trip -> trips.update(cancel(trip, NO_DRIVER)));
        trips.forgetDriver(accountId);
    }

    /** @return how many trips changed or were forgotten */
    public int review() {
        final Instant now = clock.instant();
        return (int) trips.findOpen().stream().filter(each -> unitOfWork.run(() -> trips.findForChange(each.id())
                .filter(Trip::isOpen).map(this::review).orElse(false))).count()
                + trips.deleteEndedBefore(now.minus(KEPT));
    }

    private boolean review(Trip trip) {
        final Instant now = clock.instant();
        if (trip.isOver(now)) {
            seats.forgetTexts(trip.id());
            log(trip, TripEvent.Kind.CLOSED);
            return trips.update(trip.close(now));
        }
        if (!now.isBefore(trip.leavesAt())) {
            // They are on their way.
            return false;
        }
        final Optional<Trip.Destination> event = agenda.find(trip.destination().eventId())
                .map(DriveTripUseCase::destination);
        if (event.isEmpty() || !enter.isDriven(trip)) {
            final Trip cancelled = cancel(trip, event.isEmpty() ? NO_EVENT : NO_DRIVER);
            notices.send(NoticeKind.TRIP_CHANGED, List.of(trip.driverId()));
            return trips.update(cancelled);
        }
        if (event.get().equals(trip.destination())) {
            return false;
        }
        if (!event.get().startsAt().equals(trip.destination().startsAt())) {
            notices.send(NoticeKind.TRIP_CHANGED, Stream.concat(Stream.of(trip.driverId()),
                    passengers(trip).stream()).toList());
        }
        return trips.update(trip.follow(event.get(), now));
    }

    /** Tells the passengers. The caller stores what it returns. */
    private Trip cancel(Trip trip, String why) {
        notices.send(NoticeKind.TRIP_CHANGED, passengers(trip));
        seats.forgetTexts(trip.id());
        log(trip, TripEvent.Kind.CANCELLED);
        return trip.cancel(why, clock.instant());
    }

    private List<UUID> passengers(Trip trip) {
        return seats.findIn(List.of(trip.id())).stream().map(Seat::accountId).toList();
    }

    private void log(Trip trip, TripEvent.Kind kind) {
        trips.log(new TripEvent(trip.id(), null, kind, null, clock.instant()));
    }
}
