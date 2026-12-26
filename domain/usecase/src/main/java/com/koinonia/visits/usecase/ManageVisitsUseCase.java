package com.koinonia.visits.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.access.Protection;
import com.koinonia.access.Visitors;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.privacy.Purpose;
import com.koinonia.safety.Safeguards;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.visits.model.Visit;
import com.koinonia.visits.model.VisitEvent;
import com.koinonia.visits.model.VisitException;
import com.koinonia.visits.model.gateways.VisitRepository;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** From asking for a visit to its end. Only the office and who goes read the address, and it leaves a trace. */
public class ManageVisitsUseCase implements PersonalDataHolder {
    private final People people;
    private final Visitors visitors;
    private final Protection protection;
    private final Consents consents;
    private final Safeguards safeguards;
    private final HomeAddresses addresses;
    private final VisitRepository visits;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ManageVisitsUseCase(People people, Visitors visitors, Protection protection, Consents consents,
                               Safeguards safeguards, HomeAddresses addresses, VisitRepository visits,
                               Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.people = people;
        this.visitors = visitors;
        this.protection = protection;
        this.consents = consents;
        this.safeguards = safeguards;
        this.addresses = addresses;
        this.visits = visits;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** The visit the caller asked for, if it has not ended. */
    public Optional<Requested> own(String subject) {
        final UUID caller = people.caller(subject).id();
        return visits.findOpenOf(caller, null).map(visit -> new Requested(visit, name(visit.visitorId())));
    }

    public void ask(String subject) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
                throw VisitException.consentNeeded();
            }
            return open(caller, addresses.find(caller, null).orElseThrow(VisitException::addressNeeded));
        });
    }

    /** The person changed their mind. */
    public void withdraw(String subject) {
        final UUID caller = people.caller(subject).id();
        end(caller, visits.findOpenOf(caller, null).orElseThrow(VisitException::notFound), false);
    }

    /** For someone who asked the church in person or by phone. */
    public void openFor(String subject, UUID recordId) {
        final UUID keeper = people.recordKeeper(subject).id();
        unitOfWork.run(() -> open(keeper, addresses.find(null, recordId).orElseThrow(VisitException::notFound)));
    }

    /** Without addresses: each one is opened apart, and that is what leaves a trace. */
    public List<Waiting> list(String subject) {
        people.recordKeeper(subject);
        return visits.findOpen().stream().map(this::waiting).toList();
    }

    public void assign(String subject, UUID id, String code, int version) {
        final UUID keeper = people.recordKeeper(subject).id();
        final UUID visitor = protection.findByCode(code == null ? "" : code.strip()).map(Identity::id)
                .filter(visitors::mayVisit).orElseThrow(VisitException::cannotVisit);
        final Visit current = current(id, version);
        if (current.accountId() != null && safeguards.areApart(visitor, current.accountId())) {
            throw VisitException.cannotVisit();
        }
        save(current.assign(visitor), VisitEvent.Kind.ASSIGNED, keeper);
    }

    public void close(String subject, UUID id, boolean done, int version) {
        end(people.recordKeeper(subject).id(), current(id, version), done);
    }

    /** What the caller was sent to do. */
    public List<Waiting> assigned(String subject) {
        final UUID caller = people.caller(subject).id();
        return visitors.mayVisit(caller) ? visits.findOpenFor(caller).stream().map(this::waiting).toList() : List.of();
    }

    /** The address, for the office. */
    public Resident read(String subject, UUID id) {
        final UUID keeper = people.recordKeeper(subject).id();
        return read(keeper, visits.find(id).filter(visit -> visit.status().isOpen())
                .orElseThrow(VisitException::notFound));
    }

    /** The address, for who goes. */
    public Resident readAssigned(String subject, UUID id) {
        final UUID caller = people.caller(subject).id();
        return read(caller, mine(caller, id));
    }

    public void finish(String subject, UUID id) {
        final UUID caller = people.caller(subject).id();
        end(caller, mine(caller, id), true);
    }

    /** Runs in the transaction that withdraws the consent. */
    @Override
    public void erase(UUID accountId) {
        visits.findOpenOf(accountId, null).ifPresent(visit -> end(accountId, visit, false));
    }

    private Visit open(UUID by, Resident resident) {
        if (!resident.adult()) {
            throw VisitException.underage();
        }
        if (resident.address() == null) {
            throw VisitException.addressNeeded();
        }
        final Visit visit = Visit.open(resident.accountId(), resident.recordId(), clock.instant());
        if (visits.findOpenOf(resident.accountId(), resident.recordId()).isPresent() || !visits.add(visit)) {
            throw VisitException.alreadyOpen();
        }
        visits.log(new VisitEvent(visit.id(), VisitEvent.Kind.OPENED, by, null, clock.instant()));
        return visit;
    }

    private Visit mine(UUID caller, UUID id) {
        return visits.find(id).filter(visit -> visit.isFor(caller) && visitors.mayVisit(caller))
                .orElseThrow(VisitException::notFound);
    }

    private Visit current(UUID id, int version) {
        final Visit visit = visits.find(id).orElseThrow(VisitException::notFound);
        if (visit.version() != version) {
            throw VisitException.changed();
        }
        return visit;
    }

    private Resident read(UUID reader, Visit visit) {
        final Resident resident = addresses.find(visit.accountId(), visit.recordId())
                .orElseThrow(VisitException::notFound);
        visits.log(new VisitEvent(visit.id(), VisitEvent.Kind.READ, reader, visit.visitorId(), clock.instant()));
        return resident;
    }

    private void end(UUID by, Visit visit, boolean done) {
        save(visit.close(done), done ? VisitEvent.Kind.DONE : VisitEvent.Kind.CANCELLED, by);
    }

    private void save(Visit changed, VisitEvent.Kind kind, UUID by) {
        unitOfWork.run(() -> {
            if (!visits.update(changed)) {
                throw VisitException.changed();
            }
            visits.log(new VisitEvent(changed.id(), kind, by, changed.visitorId(), clock.instant()));
            if (kind == VisitEvent.Kind.ASSIGNED) {
                notices.send(NoticeKind.VISIT_ASSIGNED, List.of(changed.visitorId()));
            }
            return changed;
        });
    }

    private Waiting waiting(Visit visit) {
        return new Waiting(visit, addresses.find(visit.accountId(), visit.recordId()).map(Resident::name).orElse(null),
                name(visit.visitorId()));
    }

    private String name(UUID accountId) {
        return accountId == null ? null : people.findAll(List.of(accountId)).stream().map(Identity::displayName)
                .filter(name -> name != null).findFirst().orElse(null);
    }

    /** @param visitor {@code null} until someone is chosen */
    public record Requested(Visit visit, String visitor) {
    }

    public record Waiting(Visit visit, String name, String visitor) {
    }
}
