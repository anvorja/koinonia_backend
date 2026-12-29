package com.koinonia.care.usecase;

import com.koinonia.access.Carers;
import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.care.model.gateways.IncidentRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.safety.Safeguards;
import com.koinonia.volunteers.HomeCompanions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** What the other use cases of this module share: who may go, and that every change leaves a trace and is told. */
public class KeepCareUseCase {
    private final People people;
    private final Carers carers;
    private final HomeCompanions cleared;
    private final Safeguards safeguards;
    private final HomeAddresses addresses;
    private final CareRepository cases;
    private final IncidentRepository incidents;
    private final Notices notices;
    private final Clock clock;

    public KeepCareUseCase(People people, Carers carers, HomeCompanions cleared, Safeguards safeguards,
                           HomeAddresses addresses, CareRepository cases, IncidentRepository incidents,
                           Notices notices, Clock clock) {
        this.people = people;
        this.carers = carers;
        this.cleared = cleared;
        this.safeguards = safeguards;
        this.addresses = addresses;
        this.cases = cases;
        this.incidents = incidents;
        this.notices = notices;
        this.clock = clock;
    }

    Instant now() {
        return clock.instant();
    }

    LocalDate today() {
        return LocalDate.ofInstant(now(), Outing.CHURCH);
    }

    /** Cleared by a pastor, not blocked, and without something unanswered about them. */
    boolean mayGo(UUID companion, CareCase care, LocalDate day) {
        return cleared.isCleared(companion, day) && isFree(companion, care);
    }

    /** The same, and nobody takes the clearance away until the current transaction ends. */
    boolean allMayGo(Collection<UUID> companions, CareCase care, LocalDate day) {
        return companions.stream().sorted()
                .allMatch(each -> cleared.isClearedUntilCommit(each, day) && isFree(each, care));
    }

    boolean mayLead(UUID carer, CareCase care) {
        return !isApart(carer, care) && !incidents.isPendingAbout(carer);
    }

    boolean isApart(UUID someone, CareCase care) {
        return someone.equals(care.accountId())
                || care.accountId() != null && safeguards.areApart(someone, care.accountId());
    }

    private boolean isFree(UUID companion, CareCase care) {
        return people.isInCommunity(companion) && !isApart(companion, care) && !incidents.isPendingAbout(companion);
    }

    Optional<Resident> resident(CareCase care) {
        return addresses.find(care.accountId(), care.recordId());
    }

    void open(CareCase care, CareEvent.Kind kind, UUID by) {
        if (!cases.add(care)) {
            throw CareException.alreadyOpen();
        }
        log(care.id(), null, kind, by, null);
        tellTeam(NoticeKind.CARE_WAITING, care, by);
    }

    void save(CareCase care, CareEvent.Kind kind, UUID by, UUID about) {
        if (!cases.update(care)) {
            throw CareException.changed();
        }
        log(care.id(), null, kind, by, about);
    }

    void save(Outing visit, CareEvent.Kind kind, UUID by) {
        if (!cases.updateVisit(visit)) {
            throw CareException.changed();
        }
        log(visit.caseId(), visit.id(), kind, by, null);
    }

    /** Whoever was going is told, except who did it. */
    void cancelOpenVisit(CareCase care, UUID by) {
        openVisit(care.id()).ifPresent(visit -> {
            save(visit.cancel(), CareEvent.Kind.CANCELLED, by);
            if (visit.status() == OutingStatus.ACCEPTED) {
                tell(NoticeKind.CARE_VISIT, visit.companions(), by);
            }
        });
    }

    Optional<Outing> openVisit(UUID caseId) {
        return cases.findVisits(caseId).stream().filter(each -> each.status().isOpen()).findFirst();
    }

    void log(UUID caseId, UUID visitId, CareEvent.Kind kind, UUID by, UUID about) {
        cases.log(new CareEvent(caseId, visitId, kind, by, about, now()));
    }

    void tellPerson(CareCase care) {
        if (care.accountId() != null) {
            notices.send(NoticeKind.CARE_CHANGED, List.of(care.accountId()));
        }
    }

    void tellResponsible(CareCase care, UUID by) {
        if (care.responsibleId() != null) {
            tell(NoticeKind.CARE_WAITING, List.of(care.responsibleId()), by);
        }
    }

    void tellTeam(NoticeKind kind, CareCase care, UUID by) {
        tell(kind, carers.team().stream().map(Identity::id).filter(each -> !isApart(each, care)).toList(), by);
    }

    void tell(NoticeKind kind, Collection<UUID> whom, UUID by) {
        final List<UUID> others = whom.stream().filter(each -> !each.equals(by)).toList();
        if (!others.isEmpty()) {
            notices.send(kind, others);
        }
    }

    /** Those who have not written it are not there. */
    Map<UUID, String> names(Collection<UUID> accounts) {
        return people.findAll(accounts.stream().distinct().toList()).stream()
                .filter(each -> each.displayName() != null)
                .collect(Collectors.toMap(Identity::id, Identity::displayName));
    }
}
