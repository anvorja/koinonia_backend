package com.koinonia.care.usecase;

import com.koinonia.access.People;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.shared.UnitOfWork;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** For who goes. They see a visit once the person accepted it, and the address only until it ends. */
public class GoToCareUseCase {
    /** After a visit there is still time to say that something went wrong. */
    static final Duration REPORTABLE = Duration.ofDays(30);

    private final People people;
    private final CareRepository cases;
    private final KeepCareUseCase keep;
    private final UnitOfWork unitOfWork;

    public GoToCareUseCase(People people, CareRepository cases, KeepCareUseCase keep, UnitOfWork unitOfWork) {
        this.people = people;
        this.cases = cases;
        this.keep = keep;
        this.unitOfWork = unitOfWork;
    }

    public List<Assigned> assigned(String subject) {
        final UUID caller = people.caller(subject).id();
        final LocalDate since = keep.today().minusDays(REPORTABLE.toDays());
        return cases.findOpen().stream().flatMap(care -> cases.findVisits(care.id()).stream()
                .filter(visit -> visit.isFor(caller) && (visit.status() == OutingStatus.ACCEPTED
                        || visit.status() == OutingStatus.DONE && !visit.day().isBefore(since)))
                .filter(visit -> keep.mayGo(caller, care, keep.today()))
                .map(visit -> assigned(care, visit, caller))).toList();
    }

    private Assigned assigned(CareCase care, Outing visit, UUID caller) {
        final Map<UUID, String> names = keep.names(Stream.concat(visit.companions().stream(),
                Stream.of(care.responsibleId() == null ? caller : care.responsibleId())).toList());
        return new Assigned(care, visit, keep.resident(care).map(Resident::name).orElse(null),
                care.responsibleId() == null ? null : names.get(care.responsibleId()), names,
                visit.showsAddress(keep.now()));
    }

    /** The whole group must still be allowed: a first visit is never for one person alone. */
    public Resident address(String subject, UUID visitId) {
        final UUID caller = people.caller(subject).id();
        final Outing visit = mine(caller, visitId).orElseThrow(CareException::notFound);
        final CareCase care = cases.find(visit.caseId()).filter(CareCase::isOpen)
                .orElseThrow(CareException::notFound);
        if (!visit.showsAddress(keep.now())
                || !visit.companions().stream().allMatch(each -> keep.mayGo(each, care, keep.today()))) {
            throw CareException.notFound();
        }
        final Resident resident = keep.resident(care).orElseThrow(CareException::notFound);
        keep.log(care.id(), visitId, CareEvent.Kind.ADDRESS_READ, caller, null);
        return resident;
    }

    public void finish(String subject, UUID visitId) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            final Outing visit = mine(caller, visitId).orElseThrow(CareException::notFound);
            final CareCase care = cases.findForChange(visit.caseId()).filter(CareCase::isOpen)
                    .orElseThrow(CareException::notFound);
            keep.save(visit.finish(keep.now()), CareEvent.Kind.DONE, caller);
            if (!cases.update(care.visited())) {
                throw CareException.changed();
            }
            keep.tellResponsible(care, caller);
            return care;
        });
    }

    /** The person said yes to these people, so without one of them there is another proposal. */
    public void cannotGo(String subject, UUID visitId) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            final Outing visit = mine(caller, visitId).orElseThrow(CareException::notFound);
            final CareCase care = cases.findForChange(visit.caseId()).orElseThrow(CareException::notFound);
            keep.cancelOpenVisit(care, caller);
            keep.tellResponsible(care, caller);
            keep.tellPerson(care);
            return care;
        });
    }

    private Optional<Outing> mine(UUID caller, UUID visitId) {
        return cases.findVisit(visitId)
                .filter(each -> each.isFor(caller) && each.status() == OutingStatus.ACCEPTED);
    }

    /**
     * @param name  of the person; {@code null} when nobody wrote it
     * @param names of who goes and of who is responsible
     */
    public record Assigned(CareCase care, Outing visit, String name, String responsible, Map<UUID, String> names,
                           boolean showsAddress) {
    }
}
