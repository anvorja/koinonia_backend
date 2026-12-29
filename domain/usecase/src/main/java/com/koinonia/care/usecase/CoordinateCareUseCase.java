package com.koinonia.care.usecase;

import com.koinonia.access.Carers;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.CareStatus;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.care.model.gateways.IncidentRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.HomeCompanions;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** For the pastors and the care team. Each case has one person responsible, and only that person arranges visits. */
public class CoordinateCareUseCase {
    static final Duration KEPT = Duration.ofDays(90);
    static final Duration INCIDENTS_KEPT = Duration.ofDays(2 * 365);
    static final Duration QUIET = Duration.ofDays(2);
    static final int UNFINISHED_DAYS = 7;

    private final People people;
    private final Carers carers;
    private final HomeCompanions cleared;
    private final HomeAddresses addresses;
    private final CareRepository cases;
    private final IncidentRepository incidents;
    private final KeepCareUseCase keep;
    private final UnitOfWork unitOfWork;

    public CoordinateCareUseCase(People people, Carers carers, HomeCompanions cleared, HomeAddresses addresses,
                                 CareRepository cases, IncidentRepository incidents, KeepCareUseCase keep,
                                 UnitOfWork unitOfWork) {
        this.people = people;
        this.carers = carers;
        this.cleared = cleared;
        this.addresses = addresses;
        this.cases = cases;
        this.incidents = incidents;
        this.keep = keep;
        this.unitOfWork = unitOfWork;
    }

    public Desk desk(String subject) {
        final UUID caller = carers.carer(subject).id();
        final List<CareCase> seen = cases.findOpen().stream().filter(each -> keep.mayLead(caller, each)).toList();
        final List<UUID> companions = cleared.cleared(keep.today()).stream().filter(people::isInCommunity).toList();
        final Map<UUID, List<Outing>> visits = seen.stream()
                .collect(Collectors.toMap(CareCase::id, each -> cases.findVisits(each.id())));
        final Map<UUID, String> names = keep.names(Stream.of(companions.stream(),
                seen.stream().map(CareCase::responsibleId).filter(Objects::nonNull),
                visits.values().stream().flatMap(List::stream).flatMap(each -> each.companions().stream()))
                .flatMap(each -> each).toList());
        return new Desk(seen.stream().map(each -> {
            final List<Outing> all = visits.get(each.id());
            return new Case(each, keep.resident(each).map(Resident::name).orElse(null),
                    each.responsibleId() == null ? null : names.get(each.responsibleId()), each.isLedBy(caller),
                    (int) all.stream().filter(visit -> visit.status() == OutingStatus.DONE).count(),
                    all.isEmpty() ? null : all.getFirst(),
                    all.isEmpty() ? List.of() : all.getFirst().companions().stream()
                            .map(who -> names.getOrDefault(who, "")).toList());
        }).toList(), carers.team(), companions.stream().map(each -> new Person(each, names.get(each))).toList());
    }

    /** For someone who asked the church in person or by phone. */
    public void register(String subject, UUID recordId, Set<Help> help, boolean allowed) {
        final UUID keeper = people.recordKeeper(subject).id();
        if (!allowed) {
            throw CareException.permissionNeeded();
        }
        unitOfWork.run(() -> {
            final Resident resident = addresses.find(null, recordId).orElseThrow(CareException::notFound);
            AskForCareUseCase.check(resident);
            keep.open(CareCase.open(resident.accountId(), recordId, help, keep.now()), CareEvent.Kind.REGISTERED,
                    keeper);
            return keeper;
        });
    }

    /** @param responsible {@code null} for the caller */
    public void give(String subject, UUID id, UUID responsible, int version) {
        final UUID caller = carers.carer(subject).id();
        final UUID chosen = responsible == null ? caller : responsible;
        final boolean ofTheTeam = carers.team().stream().map(Identity::id).anyMatch(chosen::equals);
        unitOfWork.run(() -> {
            final CareCase care = current(caller, id, version);
            if (!ofTheTeam || !keep.mayLead(chosen, care)) {
                throw CareException.cannotLead();
            }
            final CareCase given = care.giveTo(chosen);
            keep.save(given, CareEvent.Kind.ASSIGNED, caller, chosen);
            keep.tellResponsible(given, caller);
            keep.tellPerson(given);
            return given;
        });
    }

    public void propose(String subject, UUID id, LocalDate day, LocalTime at, List<UUID> companions, int version) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = mine(caller, id, version);
            if (care.talkPending()) {
                throw CareException.talkFirst();
            }
            final List<Outing> before = cases.findVisits(id);
            if (before.stream().anyMatch(each -> each.status().isOpen())) {
                throw CareException.visitOpen();
            }
            final Outing visit = Outing.propose(id, day, at, companions,
                    before.stream().noneMatch(each -> each.status() == OutingStatus.DONE), keep.now());
            if (!keep.allMayGo(visit.companions(), care, visit.day())) {
                throw CareException.cannotGo();
            }
            cases.addVisit(visit);
            keep.log(id, visit.id(), CareEvent.Kind.PROPOSED, caller, null);
            keep.tellPerson(care);
            return visit;
        });
    }

    /** What a person without the application answered by phone. Who goes there cannot be who asks. */
    public void acceptFor(String subject, UUID id, UUID visitId) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = mine(caller, id);
            final Outing visit = visit(id, visitId);
            if (care.accountId() != null) {
                throw CareException.personAnswers();
            }
            if (visit.isFor(caller)) {
                throw CareException.someoneElseAsks();
            }
            if (!keep.allMayGo(visit.companions(), care, visit.day())) {
                throw CareException.cannotGo();
            }
            keep.save(visit.answer(true, keep.now()), CareEvent.Kind.ACCEPTED_FOR, caller);
            keep.tell(NoticeKind.CARE_VISIT, visit.companions(), caller);
            return visit;
        });
    }

    public void cancelVisit(String subject, UUID id, UUID visitId) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = mine(caller, id);
            visit(id, visitId);
            keep.cancelOpenVisit(care, caller);
            keep.tellPerson(care);
            return care;
        });
    }

    /** The person said how the visit went. Until then there is no other. */
    public void talked(String subject, UUID id, int version) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = mine(caller, id, version).talked();
            keep.save(care, CareEvent.Kind.TALKED, caller, null);
            return care;
        });
    }

    public void close(String subject, UUID id, int version) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = current(caller, id, version);
            keep.cancelOpenVisit(care, caller);
            keep.save(care.close(keep.now()), CareEvent.Kind.CLOSED, caller, null);
            keep.tellResponsible(care, caller);
            keep.tellPerson(care);
            return care;
        });
    }

    /** To talk with the person. Only for who is responsible, and it leaves a trace. */
    public String phone(String subject, UUID id) {
        final UUID caller = carers.carer(subject).id();
        final CareCase care = cases.find(id).filter(each -> each.isLedBy(caller) && keep.mayLead(caller, each))
                .orElseThrow(CareException::notFound);
        final String phone = keep.resident(care).map(Resident::phone).orElse(null);
        keep.log(id, null, CareEvent.Kind.PHONE_READ, caller, null);
        return phone;
    }

    /** Nobody waits forgotten, whoever left the team is responsible for nobody, and the old is deleted. */
    public int review() {
        final Instant now = keep.now();
        final Set<UUID> team = carers.team().stream().map(Identity::id).collect(Collectors.toSet());
        return unitOfWork.run(() -> {
            int changed = cases.deleteClosedBefore(now.minus(KEPT))
                    + incidents.deleteBefore(now.minus(INCIDENTS_KEPT));
            for (final CareCase each : cases.findOpen()) {
                if (each.status() == CareStatus.ACTIVE && !team.contains(each.responsibleId())) {
                    keep.save(each.release(), CareEvent.Kind.RELEASED, null, each.responsibleId());
                    keep.tellTeam(NoticeKind.CARE_WAITING, each, null);
                    changed++;
                } else if (each.status() == CareStatus.WAITING && each.createdAt().isBefore(now.minus(QUIET))) {
                    keep.tellTeam(NoticeKind.CARE_WAITING, each, null);
                    changed++;
                }
            }
            for (final Outing each : cases.findOpenVisits()) {
                changed += follow(each) ? 1 : 0;
            }
            return changed;
        });
    }

    /** One that nobody answered or finished. */
    private boolean follow(Outing visit) {
        final LocalDate today = keep.today();
        if (!visit.day().isBefore(today)) {
            return false;
        }
        if (visit.status() == OutingStatus.ACCEPTED && !visit.day().plusDays(UNFINISHED_DAYS).isBefore(today)) {
            keep.tell(NoticeKind.CARE_VISIT, visit.companions(), null);
            return true;
        }
        keep.save(visit.cancel(), CareEvent.Kind.CANCELLED, null);
        cases.find(visit.caseId()).ifPresent(care -> keep.tellResponsible(care, null));
        return true;
    }

    private CareCase current(UUID caller, UUID id) {
        return cases.findForChange(id).filter(each -> each.isOpen() && keep.mayLead(caller, each))
                .orElseThrow(CareException::notFound);
    }

    private CareCase current(UUID caller, UUID id, int version) {
        final CareCase care = current(caller, id);
        if (care.version() != version) {
            throw CareException.changed();
        }
        return care;
    }

    private CareCase mine(UUID caller, UUID id) {
        final CareCase care = current(caller, id);
        if (!care.isLedBy(caller)) {
            throw CareException.notFound();
        }
        return care;
    }

    private CareCase mine(UUID caller, UUID id, int version) {
        final CareCase care = mine(caller, id);
        if (care.version() != version) {
            throw CareException.changed();
        }
        return care;
    }

    private Outing visit(UUID caseId, UUID visitId) {
        return cases.findVisit(visitId).filter(each -> each.caseId().equals(caseId) && each.status().isOpen())
                .orElseThrow(CareException::notFound);
    }

    /** @param companions whom a pastor cleared to be with vulnerable people */
    public record Desk(List<Case> cases, List<Identity> team, List<Person> companions) {
    }

    /** @param name {@code null} when the person has not written it */
    public record Person(UUID id, String name) {
    }

    /**
     * @param mine   the caller is responsible
     * @param visits how many were done
     * @param last   the newest visit; {@code null} without any
     */
    public record Case(CareCase care, String name, String responsible, boolean mine, int visits, Outing last,
                       List<String> companions) {
    }
}
