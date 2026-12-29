package com.koinonia.volunteers.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.MinistryLeaders;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Opportunity;
import com.koinonia.volunteers.model.Risk;
import com.koinonia.volunteers.model.VolunteerEvent;
import com.koinonia.volunteers.model.VolunteerException;
import com.koinonia.volunteers.model.gateways.CandidacyRepository;
import com.koinonia.volunteers.model.gateways.ClearanceRepository;
import com.koinonia.volunteers.model.gateways.OpportunityRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A pastor decides who may do delicate tasks, after checking it outside the application. Nobody clears themselves. */
public class ClearVolunteersUseCase {
    private final EnterServiceUseCase enter;
    private final MinistryLeaders leaders;
    private final OpportunityRepository opportunities;
    private final CandidacyRepository candidacies;
    private final ClearanceRepository clearances;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ClearVolunteersUseCase(EnterServiceUseCase enter, MinistryLeaders leaders,
                                  OpportunityRepository opportunities, CandidacyRepository candidacies,
                                  ClearanceRepository clearances, Notices notices, UnitOfWork unitOfWork,
                                  Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.opportunities = opportunities;
        this.candidacies = candidacies;
        this.clearances = clearances;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Desk desk(String subject) {
        final UUID caller = leaders.clearer(subject).id();
        final LocalDate today = EnterServiceUseCase.today(clock);
        final List<Clearance> given = clearances.findAll();
        final Map<UUID, MinistryLeaders.Led> ministries = leaders.ministries();
        final Map<UUID, Opportunity> delicate = opportunities.findOpen().stream()
                .filter(each -> each.risk().needsClearance() && ministries.containsKey(each.ministryId()))
                .collect(Collectors.toMap(Opportunity::id, Function.identity()));
        final List<Candidacy> asking = candidacies.findIn(delicate.keySet()).stream()
                .filter(each -> given.stream().noneMatch(one -> one.accountId().equals(each.accountId())
                        && one.risk() == delicate.get(each.opportunityId()).risk() && one.isCurrent(today))).toList();
        final Map<UUID, Identity> names = enter.names(Stream.of(asking.stream().map(Candidacy::accountId),
                given.stream().map(Clearance::accountId), given.stream().map(Clearance::givenBy))
                .flatMap(Function.identity()).toList());
        return new Desk(asking.stream().filter(each -> names.containsKey(each.accountId())).map(each -> {
            final Opportunity opportunity = delicate.get(each.opportunityId());
            return new Waiting(names.get(each.accountId()), opportunity.risk(), opportunity.details().title(),
                    ministries.get(opportunity.ministryId()).name(), each.accountId().equals(caller));
        }).toList(), given.stream().filter(each -> names.containsKey(each.accountId()))
                .map(each -> new Cleared(each, names.get(each.accountId()), names.get(each.givenBy()),
                        each.isCurrent(today))).toList());
    }

    public void clear(String subject, String code, Risk risk, String basis, LocalDate until) {
        final UUID caller = leaders.clearer(subject).id();
        final UUID person = enter.find(code);
        final Clearance given = Clearance.give(person, risk, basis, until, caller, EnterServiceUseCase.today(clock),
                clock.instant());
        unitOfWork.run(() -> {
            enter.holdConsent(person);
            clearances.save(given);
            opportunities.log(new VolunteerEvent(null, person, risk, VolunteerEvent.Kind.CLEARED, caller,
                    clock.instant()));
            notices.send(NoticeKind.SERVICE_CHANGED, List.of(person));
            return person;
        });
    }

    /** The person stops at once every delicate task of that kind, and who leads each one is told. */
    public void revoke(String subject, UUID accountId, String kind) {
        final UUID caller = leaders.clearer(subject).id();
        final Risk risk = Stream.of(Risk.values()).filter(each -> each.name().equals(kind)).findFirst()
                .orElseThrow(VolunteerException::notFound);
        unitOfWork.run(() -> {
            // First the services and then the clearance, as who accepts someone does, so they never wait for ever.
            final List<Opportunity> held = candidacies.findByAccount(accountId).stream()
                    .map(Candidacy::opportunityId).sorted()
                    .flatMap(id -> opportunities.findForChange(id).stream()).toList();
            if (!clearances.delete(accountId, risk)) {
                throw VolunteerException.personNotFound();
            }
            final Map<UUID, MinistryLeaders.Led> ministries = leaders.ministries();
            held.stream().filter(each -> each.isOpen() && each.risk() == risk).forEach(each -> candidacies
                    .find(each.id(), accountId).filter(Candidacy::isAssigned).ifPresent(serving -> {
                        candidacies.save(serving.dismiss(clock.instant()));
                        opportunities.log(new VolunteerEvent(each.id(), accountId, risk,
                                VolunteerEvent.Kind.DISMISSED, caller, clock.instant()));
                        final MinistryLeaders.Led ministry = ministries.get(each.ministryId());
                        if (ministry != null) {
                            notices.send(NoticeKind.SERVICE_LEFT,
                                    ministry.leaders().stream().map(Identity::id).toList());
                        }
                    }));
            opportunities.log(new VolunteerEvent(null, accountId, risk, VolunteerEvent.Kind.CLEARANCE_REVOKED, caller,
                    clock.instant()));
            notices.send(NoticeKind.SERVICE_CHANGED, List.of(accountId));
            return accountId;
        });
    }

    public record Desk(List<Waiting> waiting, List<Cleared> cleared) {
    }

    /** @param own the reader offered themselves, so somebody else has to decide */
    public record Waiting(Identity person, Risk risk, String service, String ministry, boolean own) {
    }

    /** @param by {@code null} when that person is no longer here */
    public record Cleared(Clearance clearance, Identity person, Identity by, boolean current) {
    }
}
