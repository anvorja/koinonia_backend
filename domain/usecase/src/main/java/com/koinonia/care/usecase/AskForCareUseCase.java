package com.koinonia.care.usecase;

import com.koinonia.access.People;
import com.koinonia.access.Quotas;
import com.koinonia.care.model.CareCase;
import com.koinonia.care.model.CareEvent;
import com.koinonia.care.model.CareException;
import com.koinonia.care.model.Help;
import com.koinonia.care.model.Outing;
import com.koinonia.care.model.OutingStatus;
import com.koinonia.care.model.gateways.CareRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.people.HomeAddresses;
import com.koinonia.people.HomeAddresses.Resident;
import com.koinonia.privacy.Consents;
import com.koinonia.privacy.PersonalDataHolder;
import com.koinonia.privacy.Purpose;
import com.koinonia.shared.UnitOfWork;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/** For who needs company or help at home. Nobody goes until they say yes, and they stop it whenever they want. */
public class AskForCareUseCase implements PersonalDataHolder {
    private final People people;
    private final Quotas quotas;
    private final Consents consents;
    private final HomeAddresses addresses;
    private final CareRepository cases;
    private final KeepCareUseCase keep;
    private final UnitOfWork unitOfWork;

    public AskForCareUseCase(People people, Quotas quotas, Consents consents, HomeAddresses addresses,
                             CareRepository cases, KeepCareUseCase keep, UnitOfWork unitOfWork) {
        this.people = people;
        this.quotas = quotas;
        this.consents = consents;
        this.addresses = addresses;
        this.cases = cases;
        this.keep = keep;
        this.unitOfWork = unitOfWork;
    }

    public Optional<Own> own(String subject) {
        return cases.findOpenOf(people.caller(subject).id()).map(care -> {
            final List<Outing> visits = cases.findVisits(care.id());
            final Map<UUID, String> names = keep.names(Stream.concat(Stream.of(care.responsibleId()),
                    visits.stream().flatMap(each -> each.companions().stream())).filter(Objects::nonNull).toList());
            return new Own(care, care.responsibleId() == null ? null : names.get(care.responsibleId()),
                    visits.stream().filter(each -> each.status().isOpen()).findFirst().orElse(null), names);
        });
    }

    /** Also corrects what the person asked before. */
    public void ask(String subject, Set<Help> help) {
        final UUID caller = people.caller(subject).id();
        quotas.askForCompany(subject);
        unitOfWork.run(() -> {
            if (!consents.givenUntilCommit(caller).contains(Purpose.PERSONAL_DATA)) {
                throw CareException.consentNeeded();
            }
            final Optional<CareCase> before = cases.findOpenOf(caller);
            if (before.isPresent()) {
                keep.save(before.get().needing(help), CareEvent.Kind.CORRECTED, caller, null);
                keep.tellResponsible(before.get(), caller);
                return caller;
            }
            final Resident resident = addresses.find(caller, null).orElseThrow(CareException::addressNeeded);
            check(resident);
            keep.open(CareCase.open(caller, resident.recordId(), help, keep.now()), CareEvent.Kind.ASKED, caller);
            return caller;
        });
    }

    static void check(Resident resident) {
        if (!resident.adult()) {
            throw CareException.onlyAdults();
        }
        if (resident.address() == null) {
            throw CareException.addressNeeded();
        }
    }

    public void answer(String subject, UUID visitId, boolean yes) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = cases.findOpenOf(caller).flatMap(own -> cases.findForChange(own.id()))
                    .orElseThrow(CareException::notFound);
            final Outing visit = keep.openVisit(care.id()).filter(each -> each.id().equals(visitId))
                    .orElseThrow(CareException::notFound);
            // Someone may have lost the clearance since it was proposed.
            if (yes && !keep.allMayGo(visit.companions(), care, visit.day())) {
                throw CareException.changed();
            }
            keep.save(visit.answer(yes, keep.now()), yes ? CareEvent.Kind.ACCEPTED : CareEvent.Kind.DECLINED, caller);
            if (yes || visit.status() == OutingStatus.ACCEPTED) {
                keep.tell(NoticeKind.CARE_VISIT, visit.companions(), caller);
            }
            keep.tellResponsible(care, caller);
            return caller;
        });
    }

    /** They do not want it any more. A visit that they accepted is cancelled too. */
    public void withdraw(String subject) {
        final UUID caller = people.caller(subject).id();
        unitOfWork.run(() -> {
            final CareCase care = cases.findOpenOf(caller).flatMap(own -> cases.findForChange(own.id()))
                    .orElseThrow(CareException::notFound);
            keep.cancelOpenVisit(care, caller);
            keep.save(care.close(keep.now()), CareEvent.Kind.WITHDRAWN, caller, null);
            keep.tellResponsible(care, caller);
            return caller;
        });
    }

    /** Runs in the transaction that withdraws the consent. What went wrong in a visit stays. */
    @Override
    public void erase(UUID accountId) {
        cases.findAllOf(accountId).forEach(care -> {
            keep.openVisit(care.id()).filter(each -> each.status() == OutingStatus.ACCEPTED)
                    .ifPresent(visit -> keep.tell(NoticeKind.CARE_VISIT, visit.companions(),
                            accountId));
            if (care.isOpen()) {
                keep.tellResponsible(care, accountId);
            }
            cases.delete(care.id());
            keep.log(care.id(), null, CareEvent.Kind.ERASED, accountId, null);
        });
    }

    /**
     * @param responsible {@code null} until someone is, or without a name
     * @param visit       the one that has not ended; {@code null} without one
     * @param names       of everyone who went, goes or is responsible, to report something about them
     */
    public record Own(CareCase care, String responsible, Outing visit, Map<UUID, String> names) {
    }
}
