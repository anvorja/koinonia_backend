package com.koinonia.learning.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.Quotas;
import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.LearningException;
import com.koinonia.learning.model.Review;
import com.koinonia.learning.model.Seat;
import com.koinonia.learning.model.Workshop;
import com.koinonia.learning.model.WorkshopDetails;
import com.koinonia.learning.model.gateways.WorkshopRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.shared.UnitOfWork;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Workshops for the community: who teaches proposes, and each one signs up and leaves by themselves. */
public class WorkshopsUseCase {
    private final KeepLearningUseCase keep;
    private final Quotas quotas;
    private final WorkshopRepository workshops;
    private final UnitOfWork unitOfWork;

    public WorkshopsUseCase(KeepLearningUseCase keep, Quotas quotas, WorkshopRepository workshops,
                            UnitOfWork unitOfWork) {
        this.keep = keep;
        this.quotas = quotas;
        this.workshops = workshops;
        this.unitOfWork = unitOfWork;
    }

    /** What the community may join, what this person teaches, and what they joined and was cancelled. */
    public List<Shown> list(String subject) {
        final UUID caller = keep.community(subject);
        final List<UUID> joined = workshops.findWorkshopsOf(caller);
        final List<Workshop> seen = Stream.of(
                        workshops.findCurrent(keep.now()).stream()
                                .filter(each -> each.status() == Review.PUBLISHED
                                        && keep.mayMeet(caller, each.hostId())),
                        joined.stream().flatMap(each -> workshops.find(each).stream())
                                .filter(each -> each.status() == Review.CANCELLED && !each.hasEnded(keep.now())),
                        workshops.findByHost(caller).stream())
                .flatMap(each -> each).distinct().toList();
        final Map<UUID, Identity> names = keep.names(seen.stream().map(Workshop::hostId).toList());
        return seen.stream().map(each -> shown(caller, each, names.get(each.hostId()))).toList();
    }

    public void propose(String subject, WorkshopDetails details) {
        final UUID caller = keep.ready(subject);
        requireMinors(caller, details);
        final Workshop workshop = Workshop.propose(caller, details, keep.now());
        if (workshops.findByHost(caller).stream().filter(each -> !each.hasEnded(keep.now())
                && (each.status() == Review.WAITING || each.status() == Review.PUBLISHED)).count()
                >= Workshop.MAX_PER_PERSON) {
            throw LearningException.full("Ya tienes " + Workshop.MAX_PER_PERSON + " talleres. Termina uno primero.");
        }
        quotas.offerService(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            workshops.add(workshop);
            keep.log(workshop.id(), LearningEvent.Kind.PROPOSED, caller);
            keep.tellOffice(caller);
            return workshop;
        });
    }

    public void edit(String subject, UUID id, WorkshopDetails details, int version) {
        final UUID caller = keep.ready(subject);
        requireMinors(caller, details);
        quotas.offerService(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            final Workshop next = hosted(caller, id).edit(details, version, keep.now());
            KeepLearningUseCase.require(workshops.update(next));
            keep.log(id, LearningEvent.Kind.PROPOSED, caller);
            keep.tellOffice(caller);
            return next;
        });
    }

    public void cancel(String subject, UUID id, String reason, int version) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Workshop next = hosted(caller, id).cancel(reason, version, keep.now());
            cancelled(next, caller);
            return next;
        });
    }

    /** Whoever signed up is told, except who did it. */
    void cancelled(Workshop next, UUID by) {
        KeepLearningUseCase.require(workshops.update(next));
        keep.log(next.id(), LearningEvent.Kind.CANCELLED, by);
        keep.tell(NoticeKind.WORKSHOP_CHANGED, workshops.findSeats(next.id()).stream().map(Seat::accountId).toList(),
                by);
    }

    /** @param minorId a minor whom this person represents; {@code null} when they come themselves */
    public void signUp(String subject, UUID id, UUID minorId) {
        final UUID caller = keep.ready(subject);
        quotas.signUpForEvent(subject);
        unitOfWork.run(() -> {
            keep.holdConsent(caller);
            // One at a time: the order of the list is the order in which they arrived.
            final Workshop workshop = workshops.findForChange(id).filter(each -> each.isOpen(keep.now())
                    && keep.mayMeet(caller, each.hostId())).orElseThrow(LearningException::notFound);
            if (minorId == null && workshop.hostId().equals(caller)) {
                throw LearningException.already("Este taller lo diriges tú.");
            }
            if (minorId != null) {
                if (!workshop.details().minors()) {
                    throw LearningException.invalid("Este taller es solo para adultos.");
                }
                keep.requireForMinors(workshop.hostId());
                if (!keep.represents(caller, minorId)) {
                    throw LearningException.notFound();
                }
            }
            if (workshops.findSeats(id).stream().anyMatch(each -> isFor(each, caller, minorId))) {
                throw LearningException.already("Esa persona ya está inscrita.");
            }
            final Seat seat = new Seat(UUID.randomUUID(), id, caller, minorId, keep.now());
            workshops.add(seat);
            return seat;
        });
    }

    public void leave(String subject, UUID id, UUID seatId) {
        final UUID caller = keep.caller(subject);
        unitOfWork.run(() -> {
            final Workshop workshop = workshops.findForChange(id).orElseThrow(LearningException::notFound);
            final Seat seat = workshops.findSeats(id).stream()
                    .filter(each -> each.id().equals(seatId) && each.accountId().equals(caller)).findFirst()
                    .orElseThrow(LearningException::notFound);
            leave(workshop, List.of(seat));
            return seat;
        });
    }

    /** Those who were waiting and now have a place are told. */
    void leave(Workshop workshop, List<Seat> out) {
        final List<Seat> before = workshops.findSeats(workshop.id());
        out.forEach(each -> workshops.removeSeat(each.id()));
        if (!workshop.isOpen(keep.now())) {
            return;
        }
        final int capacity = workshop.details().capacity();
        final List<Seat> waiting = before.stream().skip(capacity).toList();
        keep.tell(NoticeKind.WORKSHOP_CHANGED, before.stream().filter(each -> !out.contains(each)).limit(capacity)
                .filter(waiting::contains).map(Seat::accountId).toList(), null);
    }

    /** For who teaches it. */
    public List<Guest> guests(String subject, UUID id) {
        final UUID caller = keep.community(subject);
        final Workshop workshop = workshops.find(id).filter(each -> each.hostId().equals(caller))
                .orElseThrow(LearningException::notFound);
        return guests(workshop, caller);
    }

    List<Guest> guests(Workshop workshop, UUID reader) {
        final List<Seat> seats = workshops.findSeats(workshop.id());
        final Map<UUID, Identity> names = keep.names(seats.stream().map(Seat::accountId).toList());
        keep.log(workshop.id(), LearningEvent.Kind.GUESTS_READ, reader);
        final List<Guest> guests = new ArrayList<>();
        for (int place = 0; place < seats.size(); place++) {
            final Seat seat = seats.get(place);
            guests.add(new Guest(seat, names.get(seat.accountId()), keep.minorName(seat.accountId(), seat.minorId()),
                    place >= workshop.details().capacity()));
        }
        return guests;
    }

    private Shown shown(UUID caller, Workshop workshop, Identity host) {
        final List<Seat> seats = workshops.findSeats(workshop.id());
        final int capacity = workshop.details().capacity();
        final List<Place> own = new ArrayList<>();
        for (int place = 0; place < seats.size(); place++) {
            final Seat seat = seats.get(place);
            if (seat.accountId().equals(caller)) {
                own.add(new Place(seat, keep.minorName(caller, seat.minorId()), Math.max(0, place + 1 - capacity)));
            }
        }
        return new Shown(workshop, host, workshop.hostId().equals(caller), workshop.isOpen(keep.now()),
                Math.max(0, capacity - seats.size()), Math.max(0, seats.size() - capacity),
                workshop.details().minors() && keep.mayTeachMinors(workshop.hostId()), own);
    }

    private Workshop hosted(UUID caller, UUID id) {
        return workshops.findForChange(id).filter(each -> each.hostId().equals(caller))
                .orElseThrow(LearningException::notFound);
    }

    private void requireMinors(UUID caller, WorkshopDetails details) {
        if (details.minors() && !keep.mayTeachMinors(caller)) {
            throw LearningException.notForMinors();
        }
    }

    private static boolean isFor(Seat seat, UUID account, UUID minor) {
        return Objects.equals(seat.minorId(), minor) && (minor != null || seat.accountId().equals(account));
    }

    /**
     * @param free    places left
     * @param waiting how many wait for one
     * @param minors  minors may sign up today
     */
    public record Shown(Workshop workshop, Identity host, boolean mine, boolean open, int free, int waiting,
                        boolean minors, List<Place> own) {
    }

    /** @param waiting position among those who wait; 0 when they have a place */
    public record Place(Seat seat, String minorName, int waiting) {
    }

    /** @param minorName who comes, when it is not the adult */
    public record Guest(Seat seat, Identity adult, String minorName, boolean waiting) {
    }
}
