package com.koinonia.care.usecase;

import com.koinonia.access.Carers;
import com.koinonia.access.Identity;
import com.koinonia.access.Protection;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.Incident;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.care.model.gateways.IncidentRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/** Something went wrong in a visit. Whom it is about stops at once, and never learns that it was reported. */
public class AttendIncidentsUseCase {
    private final Protection protection;
    private final Carers carers;
    private final HomeAddresses residents;
    private final CareRepository cases;
    private final IncidentRepository incidents;
    private final KeepCareUseCase keep;
    private final UnitOfWork unitOfWork;

    public AttendIncidentsUseCase(Protection protection, Carers carers, HomeAddresses residents,
                                  CareRepository cases, IncidentRepository incidents, KeepCareUseCase keep,
                                  UnitOfWork unitOfWork) {
        this.protection = protection;
        this.carers = carers;
        this.residents = residents;
        this.cases = cases;
        this.incidents = incidents;
        this.keep = keep;
        this.unitOfWork = unitOfWork;
    }

    /** For who was visited, who went and who is responsible. */
    public void report(String subject, UUID caseId, UUID aboutId, String text) {
        final UUID caller = protection.reporter(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = cases.findForChange(caseId).orElseThrow(CareException::notFound);
            final List<UUID> involved = involved(care);
            if (!involved.contains(caller)) {
                throw CareException.notFound();
            }
            if (aboutId != null && !involved.contains(aboutId)) {
                throw CareException.invalid("Elige a alguien de la lista o «Nadie en particular».");
            }
            final Incident incident = Incident.report(care, caller, aboutId, text, keep.now());
            incidents.add(incident);
            keep.log(caseId, null, CareEvent.Kind.INCIDENT_REPORTED, caller, null);
            if (aboutId != null && care.isOpen()) {
                stop(care, aboutId);
            }
            keep.tell(NoticeKind.CARE_INCIDENT, carers.team().stream().map(Identity::id)
                    .filter(incident::mayBeReadBy).toList(), caller);
            return incident;
        });
    }

    /** Without saying why: the other companions and the person see the same as in any other change. */
    private void stop(CareCase care, UUID about) {
        if (keep.openVisit(care.id()).filter(each -> each.isFor(about)).isPresent()) {
            keep.cancelOpenVisit(care, null);
            keep.tellPerson(care);
        }
        if (care.isLedBy(about)) {
            keep.save(care.release(), CareEvent.Kind.RELEASED, null, null);
        }
    }

    public List<Reported> list(String subject) {
        final UUID caller = carers.carer(subject).id();
        final List<Incident> seen = incidents.findAll().stream().filter(each -> each.mayBeReadBy(caller)).toList();
        seen.stream().filter(each -> !each.isReviewed()).forEach(each ->
                keep.log(each.caseId(), null, CareEvent.Kind.INCIDENT_READ, caller, null));
        final Map<UUID, String> names = keep.names(seen.stream().flatMap(each ->
                Stream.of(each.reportedBy(), each.aboutId(), each.reviewedBy())).filter(Objects::nonNull).toList());
        return seen.stream().map(each -> new Reported(each,
                residents.find(each.personId(), each.recordId()).map(Resident::name).orElse(null),
                names.get(each.reportedBy()), each.aboutId() == null ? null : names.get(each.aboutId()),
                each.reviewedBy() == null ? null : names.get(each.reviewedBy()))).toList();
    }

    public void review(String subject, UUID id, String outcome) {
        final UUID caller = carers.carer(subject).id();
        unitOfWork.run(() -> {
            final Incident incident = incidents.find(id).filter(each -> each.mayBeReadBy(caller))
                    .orElseThrow(CareException::notFound).review(caller, outcome, keep.now());
            if (!incidents.review(incident)) {
                throw CareException.changed();
            }
            keep.log(incident.caseId(), null, CareEvent.Kind.INCIDENT_REVIEWED, caller, null);
            return incident;
        });
    }

    /** Whoever was only proposed never went, and the person may not know them. */
    private List<UUID> involved(CareCase care) {
        final Stream<UUID> went = cases.findVisits(care.id()).stream()
                .filter(each -> each.status() != OutingStatus.PROPOSED && each.status() != OutingStatus.DECLINED)
                .map(Outing::companions).flatMap(List::stream);
        return Stream.concat(Stream.of(care.accountId(), care.responsibleId()), went).filter(Objects::nonNull)
                .distinct().toList();
    }

    /** @param about {@code null} when it is about nobody of the case, or without a name */
    public record Reported(Incident incident, String person, String reporter, String about, String reviewer) {
    }
}
