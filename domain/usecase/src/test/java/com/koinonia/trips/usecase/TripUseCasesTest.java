package com.koinonia.trips.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.events.Agenda;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.SentNotices;
import com.koinonia.people.MinorRecords;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.DomainException;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.trips.TripFigures;
import com.koinonia.trips.model.Seat;
import com.koinonia.trips.model.Trip;
import com.koinonia.trips.model.TripEvent;
import com.koinonia.trips.model.gateways.SeatRepository;
import com.koinonia.trips.model.gateways.TripRepository;
import com.koinonia.volunteers.Drivers;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TripUseCasesTest {
    private static final UnitOfWork DIRECT = new UnitOfWork() {
        @Override
        public <T> T run(Supplier<T> work) {
            return work.get();
        }
    };
    private static final String PHONE = "+573001234567";
    private static final Agenda.Meeting CULT = new Agenda.Meeting(UUID.randomUUID(), "Culto",
            Instant.parse("2027-01-03T15:00:00Z"), Instant.parse("2027-01-03T17:00:00Z"));

    private final Map<String, UUID> ids = new LinkedHashMap<>();
    private final Set<UUID> outside = new HashSet<>();
    private final Set<UUID> silent = new HashSet<>();
    private final Set<UUID> minors = new HashSet<>();
    private final Set<UUID> driving = new HashSet<>();
    private final Set<UUID> hidden = new HashSet<>();
    private final Set<Set<UUID>> apart = new HashSet<>();
    private final Quotas quotas = mock(Quotas.class);
    private final Trips trips = new Trips();
    private final Seats seats = new Seats();
    private final SentNotices notices = new SentNotices();
    private final Moment clock = new Moment();
    private Agenda.Meeting event = CULT;
    private TakeTripUseCase take;
    private DriveTripUseCase drive;
    private KeepTripsUseCase keep;
    private CountTripsUseCase count;

    @BeforeEach
    void aChurchWithADriver() {
        List.of("ana", "beto", "carla", "driver").forEach(each -> ids.put(each, UUID.randomUUID()));
        driving.add(ids.get("driver"));
        final People people = mock(People.class);
        when(people.caller(anyString())).thenAnswer(call -> identity(call.getArgument(0)));
        when(people.isInCommunity(any())).thenAnswer(call -> !outside.contains(call.<UUID>getArgument(0)));
        when(people.mayLook(anyString())).thenAnswer(call ->
                !outside.contains(identity(call.getArgument(0)).id()));
        when(people.findAll(any())).thenAnswer(call -> ids.keySet().stream().map(this::identity)
                .filter(each -> call.<Collection<UUID>>getArgument(0).contains(each.id())).toList());
        final Consents consents = mock(Consents.class);
        when(consents.given(any())).thenAnswer(call -> consent(call.getArgument(0)));
        when(consents.givenUntilCommit(any())).thenAnswer(call -> consent(call.getArgument(0)));
        final Safeguards safeguards = mock(Safeguards.class);
        when(safeguards.areApart(any(), any()))
                .thenAnswer(call -> apart.contains(new HashSet<>(List.of(call.getArguments()))));
        when(safeguards.isProfileHidden(any())).thenAnswer(call -> hidden.contains(call.<UUID>getArgument(0)));
        final MinorRecords records = mock(MinorRecords.class);
        when(records.isAdult(any())).thenAnswer(call -> !minors.contains(call.<UUID>getArgument(0)));
        final Drivers drivers = mock(Drivers.class);
        when(drivers.mayDrive(any(), any())).thenAnswer(call -> driving.contains(call.<UUID>getArgument(0)));
        when(drivers.mayDriveUntilCommit(any(), any()))
                .thenAnswer(call -> driving.contains(call.<UUID>getArgument(0)));
        final Agenda agenda = mock(Agenda.class);
        when(agenda.upcoming()).thenAnswer(call -> event == null ? List.of() : List.of(event));
        when(agenda.find(any())).thenAnswer(call -> Optional.ofNullable(event)
                .filter(each -> each.id().equals(call.getArgument(0))));
        final EnterTripUseCase enter = new EnterTripUseCase(people, consents, safeguards, records, drivers);
        take = new TakeTripUseCase(enter, drivers, agenda, quotas, trips, seats, notices, DIRECT, clock);
        drive = new DriveTripUseCase(enter, drivers, agenda, quotas, trips, seats, notices, DIRECT, clock);
        count = new CountTripsUseCase(enter, trips, seats, clock);
        keep = new KeepTripsUseCase(enter, take, agenda, trips, seats, notices, DIRECT, clock);
    }

    @Test
    void onlyWhoAPastorClearedTakesPeople() {
        refused("NOT_DRIVER", () -> drive.publish("ana", CULT.id(), plan(3)));
        assertThat(take.board("ana").driving()).isFalse();
        assertThat(take.board("ana").events()).isEmpty();
        assertThat(take.board("driver").events()).containsExactly(CULT);
        refused("INVALID_TRIP", () -> drive.publish("driver", null, plan(3)));
        refused("EVENT_NOT_FOUND", () -> drive.publish("driver", UUID.randomUUID(), plan(3)));
        final UUID id = publish(3);
        verify(quotas).askForTrip("driver");
        assertThat(card("ana", id).driver()).isEqualTo("driver");
        assertThat(card("driver", id).own()).isTrue();
        for (int number = 1; number < Trip.MAX_OPEN; number++) {
            publish(1);
        }
        refused("TOO_MANY_TRIPS", () -> publish(1));
        hidden.add(ids.get("driver"));
        assertThat(take.board("ana").trips()).isEmpty();
        refused("TRIP_OVER", () -> ask("ana", id, 1));
        refused("NOT_DRIVER", () -> drive.edit("driver", id, plan(2), 1));
    }

    @Test
    void onlyVerifiedAdultsWithConsentAskForAPlace() {
        final UUID id = publish(3);
        outside.add(ids.get("ana"));
        refused("COMMUNITY_ONLY", () -> take.board("ana"));
        outside.clear();
        silent.add(ids.get("ana"));
        assertThat(take.board("ana").need()).isEqualTo(EnterTripUseCase.Need.CONSENT);
        refused("NOT_READY", () -> ask("ana", id, 1));
        silent.clear();
        minors.add(ids.get("ana"));
        assertThat(take.board("ana").need()).isEqualTo(EnterTripUseCase.Need.ADULT);
        refused("NOT_READY", () -> ask("ana", id, 1));
        minors.clear();
        refused("INVALID_TRIP", () -> ask("driver", id, 1));
        refused("NOT_FOUND", () -> ask("ana", UUID.randomUUID(), 1));
        apart.add(Set.of(ids.get("ana"), ids.get("driver")));
        assertThat(take.board("ana").trips()).isEmpty();
        refused("NOT_FOUND", () -> ask("ana", id, 1));
        apart.clear();
        ask("ana", id, 1);
        refused("ALREADY_ASKED", () -> ask("ana", id, 1));
        assertThat(told(NoticeKind.TRIP_ASKED)).containsExactly(ids.get("driver"));
        clock.pass(Duration.ofDays(6));
        refused("TRIP_OVER", () -> ask("beto", id, 1));
    }

    @Test
    void theFiguresCountOnlyTripsThatTakePeople() {
        assertThat(count.upcoming()).isEqualTo(new TripFigures.Count(0, 0, 0));
        final UUID id = publish(3);
        publish(1);
        ask("ana", id, 2);
        assertThat(count.upcoming()).isEqualTo(new TripFigures.Count(2, 4, 2));
        drive.answer("driver", id, ids.get("ana"), true);
        assertThat(count.upcoming()).isEqualTo(new TripFigures.Count(2, 2, 0));
        driving.clear();
        assertThat(count.upcoming()).isEqualTo(new TripFigures.Count(0, 0, 0));
    }

    @Test
    void theLastPlacesAreGivenOnceAndOnlyWhoIsConfirmedKnowsWhereTheyMeet() {
        final UUID id = publish(3);
        ask("ana", id, 2);
        ask("beto", id, 2);
        assertThat(card("driver", id).waiting()).isEqualTo(2);
        assertThat(card("ana", id).inside()).isFalse();
        assertThat(card("ana", id).waiting()).isZero();
        refused("NOT_FOUND", () -> drive.people("ana", id));
        refused("NOT_FOUND", () -> drive.answer("ana", id, ids.get("ana"), true));
        assertThat(drive.people("driver", id)).extracting(DriveTripUseCase.Passenger::phone).containsOnlyNulls();
        drive.answer("driver", id, ids.get("ana"), true);
        refused("TRIP_CHANGED", () -> drive.answer("driver", id, ids.get("ana"), true));
        assertThat(drive.people("driver", id).getFirst().phone()).isEqualTo(PHONE);
        assertThat(card("ana", id).inside()).isTrue();
        assertThat(card("beto", id).spots()).isOne();
        refused("TRIP_FULL", () -> drive.answer("driver", id, ids.get("beto"), true));
        refused("TRIP_FULL", () -> ask("carla", id, 2));
        ask("carla", id, 1);
        drive.answer("driver", id, ids.get("beto"), false);
        refused("ALREADY_ASKED", () -> ask("beto", id, 1));
        take.leave("beto", id);
        assertThat(seats.find(id, ids.get("beto"))).isPresent();
        take.leave("ana", id);
        assertThat(told(NoticeKind.TRIP_LEFT)).containsExactly(ids.get("driver"));
        drive.answer("driver", id, ids.get("carla"), true);
        drive.dismiss("driver", id, ids.get("carla"));
        refused("TRIP_CHANGED", () -> drive.dismiss("driver", id, ids.get("carla")));
        refused("NOT_FOUND", () -> drive.dismiss("driver", id, ids.get("ana")));
        assertThat(trips.events).extracting(TripEvent::kind).containsExactly(TripEvent.Kind.PUBLISHED,
                TripEvent.Kind.CONFIRMED, TripEvent.Kind.DECLINED, TripEvent.Kind.LEFT, TripEvent.Kind.CONFIRMED,
                TripEvent.Kind.DISMISSED);
    }

    @Test
    void anAnswerChecksAgainWhoGoesAndWhoDrives() {
        final UUID id = publish(3);
        ask("ana", id, 1);
        apart.add(Set.of(ids.get("ana"), ids.get("driver")));
        refused("NOT_READY", () -> drive.answer("driver", id, ids.get("ana"), true));
        apart.clear();
        silent.add(ids.get("ana"));
        refused("NOT_READY", () -> drive.answer("driver", id, ids.get("ana"), true));
        silent.clear();
        driving.clear();
        refused("NOT_DRIVER", () -> drive.answer("driver", id, ids.get("ana"), true));
        clock.pass(Duration.ofDays(6));
        refused("TRIP_OVER", () -> drive.answer("driver", id, ids.get("ana"), true));
    }

    @Test
    void whoGoesKnowsWhatChangedAndHowItEnded() {
        final UUID id = publish(3);
        ask("ana", id, 1);
        ask("beto", id, 1);
        drive.answer("driver", id, ids.get("ana"), true);
        final int before = told(NoticeKind.TRIP_CHANGED).size();
        drive.edit("driver", id, plan(2), 1);
        assertThat(told(NoticeKind.TRIP_CHANGED)).hasSize(before);
        drive.edit("driver", id, new Trip.Plan("Sur", LocalDateTime.of(2027, 1, 3, 8, 30), 2, null, "Portería",
                "Renault gris", null, null), 2);
        assertThat(told(NoticeKind.TRIP_CHANGED)).hasSize(before + 1).last().isEqualTo(ids.get("ana"));
        refused("TRIP_CHANGED", () -> drive.edit("driver", id, plan(2), 1));
        trips.busy = true;
        refused("TRIP_CHANGED", () -> drive.edit("driver", id, plan(2), 3));
        trips.busy = false;
        drive.close("driver", id, 3);
        assertThat(told(NoticeKind.TRIP_CHANGED)).hasSize(before + 2).last().isEqualTo(ids.get("beto"));
        assertThat(seats.all.values()).extracting(Seat::phone).containsOnlyNulls();
        assertThat(card("ana", id).trip().plan().meeting()).isNull();
        take.leave("ana", id);
        assertThat(told(NoticeKind.TRIP_LEFT)).isEmpty();

        final UUID cancelled = publish(3);
        ask("ana", cancelled, 1);
        ask("beto", cancelled, 1);
        drive.answer("driver", cancelled, ids.get("ana"), true);
        final int sent = told(NoticeKind.TRIP_CHANGED).size();
        drive.cancel("driver", cancelled, "Se dañó el carro", 1);
        assertThat(told(NoticeKind.TRIP_CHANGED)).hasSize(sent + 2);
        clock.pass(Duration.ofDays(31));
        assertThat(keep.review()).isEqualTo(2);
        assertThat(trips.all).isEmpty();
    }

    @Test
    void aTripFollowsItsEvent() {
        final UUID id = publish(3);
        ask("ana", id, 1);
        assertThat(keep.review()).isZero();
        event = new Agenda.Meeting(CULT.id(), "Culto especial", CULT.startsAt(), CULT.endsAt());
        assertThat(keep.review()).isOne();
        assertThat(told(NoticeKind.TRIP_CHANGED)).isEmpty();
        assertThat(card("ana", id).trip().destination().title()).isEqualTo("Culto especial");
        event = new Agenda.Meeting(CULT.id(), "Culto especial", CULT.startsAt().plusSeconds(1800), CULT.endsAt());
        assertThat(keep.review()).isOne();
        assertThat(told(NoticeKind.TRIP_CHANGED)).containsExactly(ids.get("driver"), ids.get("ana"));
        event = null;
        assertThat(keep.review()).isOne();
        assertThat(card("ana", id).trip().endedWhy()).contains("encuentro");
        assertThat(told(NoticeKind.TRIP_CHANGED)).hasSize(4);
    }

    @Test
    void withoutTheClearanceTheTripIsCancelledAndAnOldOneEndsAlone() {
        final UUID id = publish(3);
        ask("ana", id, 1);
        clock.now = Instant.parse("2027-01-03T14:30:00Z");
        driving.clear();
        assertThat(keep.review()).isZero();
        clock.pass(Duration.ofHours(8));
        assertThat(keep.review()).isOne();
        assertThat(card("ana", id).trip().status()).isEqualTo(Trip.Status.CLOSED);
        clock.now = Instant.parse("2026-12-29T15:00:00Z");
        driving.add(ids.get("driver"));
        final UUID other = publish(3);
        ask("ana", other, 1);
        driving.clear();
        assertThat(keep.review()).isOne();
        assertThat(card("ana", other).trip().status()).isEqualTo(Trip.Status.CANCELLED);
    }

    @Test
    void someoneLeavesAndTheirDataIsForgotten() {
        final UUID id = publish(3);
        take.leave("ana", id);
        take.leave("ana", UUID.randomUUID());
        ask("ana", id, 1);
        ask("beto", id, 1);
        ask("carla", id, 1);
        drive.answer("driver", id, ids.get("ana"), true);
        drive.answer("driver", id, ids.get("beto"), false);
        keep.erase(ids.get("ana"));
        keep.erase(ids.get("beto"));
        assertThat(seats.all.values()).extracting(Seat::accountId).containsExactly(ids.get("carla"));
        assertThat(told(NoticeKind.TRIP_LEFT)).containsExactly(ids.get("driver"));
        keep.erase(ids.get("driver"));
        final TakeTripUseCase.Card left = card("carla", id);
        assertThat(left.driver()).isNull();
        assertThat(left.trip().status()).isEqualTo(Trip.Status.CANCELLED);
        assertThat(told(NoticeKind.TRIP_CHANGED)).last().isEqualTo(ids.get("carla"));
    }

    private UUID publish(int places) {
        return drive.publish("driver", CULT.id(), plan(places));
    }

    private static Trip.Plan plan(int places) {
        return new Trip.Plan("Sur", LocalDateTime.of(2027, 1, 3, 9, 0), places, null, "Portería", "Renault gris",
                PHONE, null);
    }

    private void ask(String subject, UUID id, int places) {
        take.ask(subject, id, places, PHONE, "Hola");
    }

    private TakeTripUseCase.Card card(String subject, UUID id) {
        return take.board(subject).trips().stream().filter(each -> each.trip().id().equals(id)).findFirst()
                .orElseThrow();
    }

    private Identity identity(String subject) {
        return new Identity(ids.get(subject), subject, subject);
    }

    private Set<Purpose> consent(UUID account) {
        return silent.contains(account) ? Set.of() : Set.of(Purpose.PERSONAL_DATA);
    }

    private List<UUID> told(NoticeKind kind) {
        return notices.all().stream().filter(each -> each.kind() == kind).map(SentNotices.Sent::accountId).toList();
    }

    private static void refused(String code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(DomainException.class,
                failure -> assertThat(failure.getCode()).isEqualTo(code));
    }

    private static final class Moment extends Clock {
        private Instant now = Instant.parse("2026-12-29T15:00:00Z");

        void pass(Duration time) {
            now = now.plus(time);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static final class Trips implements TripRepository {
        private final Map<UUID, Trip> all = new LinkedHashMap<>();
        private final List<TripEvent> events = new ArrayList<>();
        private boolean busy;

        @Override
        public Optional<Trip> find(UUID id) {
            return Optional.ofNullable(all.get(id));
        }

        @Override
        public Optional<Trip> findForChange(UUID id) {
            return find(id);
        }

        @Override
        public List<Trip> findAll(Collection<UUID> wanted) {
            return all.values().stream().filter(each -> wanted.contains(each.id())).toList();
        }

        @Override
        public List<Trip> findOpen() {
            return all.values().stream().filter(Trip::isOpen).toList();
        }

        @Override
        public List<Trip> findByDriver(UUID driverId) {
            return all.values().stream().filter(each -> each.isDrivenBy(driverId)).toList();
        }

        @Override
        public void add(Trip trip) {
            all.put(trip.id(), trip);
        }

        @Override
        public boolean update(Trip trip) {
            if (!busy) {
                all.put(trip.id(), trip);
            }
            return !busy;
        }

        @Override
        public void forgetDriver(UUID accountId) {
            all.replaceAll((id, each) -> each.isDrivenBy(accountId) ? new Trip(id, null, each.destination(),
                    each.plan(), each.status(), each.endedWhy(), each.createdAt(), each.changedAt(), each.version())
                    : each);
        }

        @Override
        public int deleteEndedBefore(Instant when) {
            final int before = all.size();
            all.values().removeIf(each -> !each.isOpen() && each.changedAt().isBefore(when));
            return before - all.size();
        }

        @Override
        public void log(TripEvent event) {
            events.add(event);
        }
    }

    private static final class Seats implements SeatRepository {
        private final Map<List<UUID>, Seat> all = new LinkedHashMap<>();

        @Override
        public Optional<Seat> find(UUID tripId, UUID accountId) {
            return Optional.ofNullable(all.get(List.of(tripId, accountId)));
        }

        @Override
        public List<Seat> findIn(Collection<UUID> tripIds) {
            return all.values().stream().filter(each -> tripIds.contains(each.tripId()))
                    .filter(each -> each.status() != Seat.Status.DECLINED).toList();
        }

        @Override
        public List<Seat> findByAccount(UUID accountId) {
            return all.values().stream().filter(each -> each.accountId().equals(accountId)).toList();
        }

        @Override
        public void save(Seat seat) {
            all.put(List.of(seat.tripId(), seat.accountId()), seat);
        }

        @Override
        public void delete(UUID tripId, UUID accountId) {
            all.remove(List.of(tripId, accountId));
        }

        @Override
        public void forgetTexts(UUID tripId) {
            all.replaceAll((key, each) -> each.tripId().equals(tripId) ? new Seat(tripId, each.accountId(),
                    each.places(), each.status(), null, null, each.changedAt()) : each);
        }
    }
}
