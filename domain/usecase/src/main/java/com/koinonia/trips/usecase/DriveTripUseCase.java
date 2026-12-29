package com.koinonia.trips.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Quotas;
import com.koinonia.events.Agenda;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripEvent;
import com.koinonia.trips.model.TripException;
import com.koinonia.trips.model.gateways.SeatRepository;
import com.koinonia.trips.model.gateways.TripRepository;
import com.koinonia.volunteers.Drivers;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Someone that a pastor let take others offers their car, and decides who comes. */
public class DriveTripUseCase {
    private final EnterTripUseCase enter;
    private final Drivers drivers;
    private final Agenda agenda;
    private final Quotas quotas;
    private final TripRepository trips;
    private final SeatRepository seats;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public DriveTripUseCase(EnterTripUseCase enter, Drivers drivers, Agenda agenda, Quotas quotas,
                            TripRepository trips, SeatRepository seats, Notices notices, UnitOfWork unitOfWork,
                            Clock clock) {
        this.enter = enter;
        this.drivers = drivers;
        this.agenda = agenda;
        this.quotas = quotas;
        this.trips = trips;
        this.seats = seats;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public UUID publish(String subject, UUID eventId, Trip.Plan plan) {
        final UUID caller = enter.requireReady(subject);
        if (eventId == null) {
            throw TripException.invalid("Elige el encuentro.");
        }
        final Trip.Destination destination = agenda.find(eventId).map(DriveTripUseCase::destination)
                .orElseThrow(TripException::eventNotFound);
        final Trip published = Trip.publish(caller, destination, plan, clock.instant());
        quotas.askForTrip(subject);
        return unitOfWork.run(() -> {
            enter.holdConsent(caller);
            requireDriver(published);
            if (trips.findByDriver(caller).stream().filter(Trip::isOpen).count() >= Trip.MAX_OPEN) {
                throw TripException.tooMany();
            }
            trips.add(published);
            log(published.id(), null, TripEvent.Kind.PUBLISHED, caller);
            return published.id();
        });
    }

    public void edit(String subject, UUID id, Trip.Plan plan, int version) {
        final UUID caller = enter.requireReady(subject);
        unitOfWork.run(() -> {
            final Trip current = own(caller, id);
            final List<Seat> all = seats.findIn(List.of(id));
            final Trip next = save(current, version,
                    each -> each.edit(plan, TakeTripUseCase.taken(all), clock.instant()));
            requireDriver(next);
            log(id, null, TripEvent.Kind.EDITED, caller);
            if (changesPlans(current.plan(), next.plan())) {
                notices.send(NoticeKind.TRIP_CHANGED, all.stream().filter(Seat::isConfirmed).map(Seat::accountId)
                        .toList());
            }
            return id;
        });
    }

    /** They arrived. Whoever still waited for an answer has to know that it will not come. */
    public void close(String subject, UUID id, int version) {
        end(enter.caller(subject), id, version, TripEvent.Kind.CLOSED, each -> each.close(clock.instant()));
    }

    public void cancel(String subject, UUID id, String why, int version) {
        end(enter.caller(subject), id, version, TripEvent.Kind.CANCELLED,
                each -> each.cancel(why, clock.instant()));
    }

    private void end(UUID caller, UUID id, int version, TripEvent.Kind kind, UnaryOperator<Trip> change) {
        unitOfWork.run(() -> {
            save(own(caller, id), version, change);
            final List<UUID> told = seats.findIn(List.of(id)).stream()
                    .filter(each -> kind == TripEvent.Kind.CANCELLED || !each.isConfirmed()).map(Seat::accountId)
                    .toList();
            seats.forgetTexts(id);
            log(id, null, kind, caller);
            notices.send(NoticeKind.TRIP_CHANGED, told);
            return id;
        });
    }

    public List<Passenger> people(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        trips.find(id).filter(each -> each.isDrivenBy(caller)).orElseThrow(TripException::notFound);
        final List<Seat> found = seats.findIn(List.of(id));
        final Map<UUID, Identity> names = enter.names(found.stream().map(Seat::accountId).toList());
        return found.stream().filter(each -> names.containsKey(each.accountId()))
                .map(each -> new Passenger(each, names.get(each.accountId()),
                        each.isConfirmed() ? each.phone() : null)).toList();
    }

    public void answer(String subject, UUID id, UUID accountId, boolean accepted) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            if (accepted) {
                enter.holdConsent(accountId);
            }
            // One at a time: the last place is given only once.
            final Trip trip = own(caller, id);
            final Seat asked = seats.find(id, accountId).orElseThrow(TripException::notFound);
            if (accepted) {
                requireAble(trip, asked);
            }
            seats.save(asked.answer(accepted, clock.instant()));
            log(id, accountId, accepted ? TripEvent.Kind.CONFIRMED : TripEvent.Kind.DECLINED, caller);
            notices.send(NoticeKind.TRIP_CHANGED, List.of(accountId));
            return id;
        });
    }

    public void dismiss(String subject, UUID id, UUID accountId) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            own(caller, id);
            seats.save(seats.find(id, accountId).orElseThrow(TripException::notFound).dismiss(clock.instant()));
            log(id, accountId, TripEvent.Kind.DISMISSED, caller);
            notices.send(NoticeKind.TRIP_CHANGED, List.of(accountId));
            return id;
        });
    }

    private void requireAble(Trip trip, Seat asked) {
        if (!trip.receives(clock.instant())) {
            throw TripException.over();
        }
        requireDriver(trip);
        if (!enter.isReady(asked.accountId()) || enter.areApart(trip.driverId(), asked.accountId())) {
            throw TripException.notReady("Esa persona no puede viajar aquí por ahora.");
        }
        // Someone already confirmed is counted, and then refused by the seat itself.
        if (asked.status() == Seat.Status.ASKED && TakeTripUseCase.taken(seats.findIn(List.of(trip.id())))
                + asked.places() > trip.plan().seats()) {
            throw TripException.full();
        }
    }

    private void requireDriver(Trip trip) {
        if (!enter.isDriven(trip) || !drivers.mayDriveUntilCommit(trip.driverId(), trip.day())) {
            throw TripException.notDriver();
        }
    }

    private Trip own(UUID caller, UUID id) {
        return trips.findForChange(id).filter(each -> each.isDrivenBy(caller)).orElseThrow(TripException::notFound);
    }

    private Trip save(Trip current, int version, UnaryOperator<Trip> change) {
        if (current.version() != version) {
            throw TripException.changed();
        }
        final Trip next = change.apply(current);
        if (!trips.update(next)) {
            throw TripException.changed();
        }
        return next;
    }

    private void log(UUID id, UUID accountId, TripEvent.Kind kind, UUID by) {
        trips.log(new TripEvent(id, accountId, kind, by, clock.instant()));
    }

    static Trip.Destination destination(Agenda.Meeting meeting) {
        return new Trip.Destination(meeting.id(), meeting.title(), meeting.startsAt(), meeting.endsAt());
    }

    private static boolean changesPlans(Trip.Plan before, Trip.Plan after) {
        return !before.leavesAt().equals(after.leavesAt()) || !before.meeting().equals(after.meeting())
                || !before.car().equals(after.car());
    }

    /** @param phone only once confirmed; {@code null} when the person does not share it */
    public record Passenger(Seat seat, Identity identity, String phone) {
    }
}
