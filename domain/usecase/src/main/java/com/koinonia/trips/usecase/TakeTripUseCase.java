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
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Someone looks for a place in a car. The rest of the community does not know who goes. */
public class TakeTripUseCase {
    private final EnterTripUseCase enter;
    private final Drivers drivers;
    private final Agenda agenda;
    private final Quotas quotas;
    private final TripRepository trips;
    private final SeatRepository seats;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public TakeTripUseCase(EnterTripUseCase enter, Drivers drivers, Agenda agenda, Quotas quotas,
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

    /** Those that still leave, and those of the reader until they are forgotten. */
    public Board board(String subject) {
        final UUID caller = enter.requireCommunity(subject);
        final Instant now = clock.instant();
        final Map<UUID, Seat> own = seats.findByAccount(caller).stream()
                .collect(Collectors.toMap(Seat::tripId, Function.identity()));
        final List<Trip> found = Stream.of(trips.findByDriver(caller).stream(),
                        trips.findAll(own.keySet()).stream(),
                        trips.findOpen().stream().filter(each -> each.receives(now) && enter.isDriven(each)
                                && !enter.areApart(caller, each.driverId())))
                .flatMap(Function.identity())
                .collect(Collectors.toMap(Trip::id, Function.identity(), (one, same) -> one)).values().stream()
                .sorted(Comparator.comparing((Trip each) -> !each.isOpen()).thenComparing(Trip::leavesAt)
                        .thenComparing(Trip::id)).toList();
        final Map<UUID, List<Seat>> taken = seats.findIn(found.stream().map(Trip::id).toList()).stream()
                .collect(Collectors.groupingBy(Seat::tripId));
        final Map<UUID, Identity> names = enter.names(found.stream().map(Trip::driverId).filter(Objects::nonNull)
                .toList());
        final boolean driving = drivers.mayDrive(caller, LocalDate.ofInstant(now, Trip.CHURCH));
        return new Board(found.stream().map(each -> card(caller, each, own.get(each.id()),
                taken.getOrDefault(each.id(), List.of()), names.get(each.driverId()), now)).toList(),
                driving ? agenda.upcoming() : List.of(), driving, enter.need(caller).orElse(null));
    }

    private static Card card(UUID caller, Trip trip, Seat mine, List<Seat> all, Identity driver, Instant now) {
        final boolean own = trip.isDrivenBy(caller);
        final int spots = Math.max(0, trip.plan().seats() - taken(all));
        return new Card(trip, driver == null ? null : driver.displayName(), spots, trip.receives(now), mine, own,
                own || mine != null && mine.isConfirmed(),
                own ? (int) all.stream().filter(each -> !each.isConfirmed()).count() : 0);
    }

    public void ask(String subject, UUID id, int places, String phone, String message) {
        final UUID caller = enter.requireReady(subject);
        final Seat asked = Seat.ask(id, caller, places, phone, message, clock.instant());
        quotas.askForTrip(subject);
        unitOfWork.run(() -> {
            enter.holdConsent(caller);
            final Trip trip = trips.findForChange(id).filter(each -> each.driverId() != null
                    && !enter.areApart(caller, each.driverId())).orElseThrow(TripException::notFound);
            if (trip.isDrivenBy(caller)) {
                throw TripException.invalid("Ya conduces este viaje.");
            }
            if (!trip.receives(clock.instant()) || !enter.isDriven(trip)) {
                throw TripException.over();
            }
            if (seats.find(id, caller).isPresent()) {
                throw TripException.alreadyAsked();
            }
            if (taken(seats.findIn(List.of(id))) + places > trip.plan().seats()) {
                throw TripException.full();
            }
            seats.save(asked);
            notices.send(NoticeKind.TRIP_ASKED, List.of(trip.driverId()));
            return id;
        });
    }

    /** Takes back what was asked, or frees the place. After a no it changes nothing. */
    public void leave(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            leave(caller, id);
            return id;
        });
    }

    /** Inside a transaction. */
    void leave(UUID caller, UUID id) {
        trips.findForChange(id).ifPresent(trip -> seats.find(id, caller)
                .filter(each -> each.status() != Seat.Status.DECLINED).ifPresent(left -> {
                    seats.delete(id, caller);
                    if (left.isConfirmed() && trip.isOpen()) {
                        trips.log(new TripEvent(id, caller, TripEvent.Kind.LEFT, caller, clock.instant()));
                        if (trip.driverId() != null) {
                            notices.send(NoticeKind.TRIP_LEFT, List.of(trip.driverId()));
                        }
                    }
                }));
    }

    static int taken(List<Seat> all) {
        return all.stream().filter(Seat::isConfirmed).mapToInt(Seat::places).sum();
    }

    /**
     * @param events  where the reader may take people; empty when they do not drive
     * @param driving a pastor lets the reader take people today
     * @param need    what the reader has to do before asking; {@code null} when nothing
     */
    public record Board(List<Card> trips, List<Agenda.Meeting> events, boolean driving, EnterTripUseCase.Need need) {
    }

    /**
     * @param driver   {@code null} when that person is no longer here
     * @param receives people may still ask
     * @param mine     what the reader asked; {@code null} when nothing
     * @param own      the reader drives
     * @param inside   the reader drives or was confirmed, so they may read where they meet
     * @param waiting  how many wait for an answer, only for who drives
     */
    public record Card(Trip trip, String driver, int spots, boolean receives, Seat mine, boolean own, boolean inside,
                       int waiting) {
    }
}
