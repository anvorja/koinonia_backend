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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** Whoever leads a ministry says what it needs and chooses who serves. Leading one says nothing about others. */
public class OrganizeServiceUseCase {
    private final EnterServiceUseCase enter;
    private final MinistryLeaders leaders;
    private final OpportunityRepository opportunities;
    private final CandidacyRepository candidacies;
    private final ClearanceRepository clearances;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public OrganizeServiceUseCase(EnterServiceUseCase enter, MinistryLeaders leaders,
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
        final Map<UUID, MinistryLeaders.Led> ministries = leaders.organizer(subject).ministries();
        final List<Opportunity> found = opportunities.findByMinistries(ministries.keySet());
        final Map<UUID, List<Candidacy>> people = candidacies.findIn(found.stream().map(Opportunity::id).toList())
                .stream().collect(Collectors.groupingBy(Candidacy::opportunityId));
        return new Desk(ministries.entrySet().stream().map(each -> new Ministry(each.getKey(), each.getValue().name()))
                .sorted((one, other) -> one.name().compareToIgnoreCase(other.name())).toList(),
                found.stream().map(each -> {
                    final List<Candidacy> own = people.getOrDefault(each.id(), List.of());
                    final int assigned = (int) own.stream().filter(Candidacy::isAssigned).count();
                    return new Organized(each, ministries.get(each.ministryId()).name(), assigned,
                            own.size() - assigned);
                }).toList());
    }

    public UUID publish(String subject, UUID ministryId, Risk risk, Opportunity.Details details) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        final Opportunity published = Opportunity.publish(ministryId, risk, details, EnterServiceUseCase.today(clock),
                clock.instant());
        if (!caller.ministries().containsKey(ministryId)) {
            throw VolunteerException.notFound();
        }
        return unitOfWork.run(() -> {
            if (opportunities.findByMinistries(Set.of(ministryId)).stream().filter(Opportunity::isOpen).count()
                    >= Opportunity.MAX_OPEN) {
                throw VolunteerException.tooMany();
            }
            opportunities.add(published);
            log(published, null, VolunteerEvent.Kind.PUBLISHED, caller.id());
            return published.id();
        });
    }

    public void edit(String subject, UUID id, Opportunity.Details details, int version) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        unitOfWork.run(() -> {
            final Opportunity current = own(caller, id);
            final List<UUID> serving = involved(id, true);
            final Opportunity next = save(current, version, each -> each.edit(details, serving.size(),
                    EnterServiceUseCase.today(clock), clock.instant()));
            log(next, null, VolunteerEvent.Kind.EDITED, caller.id());
            if (!next.details().schedule().equals(current.details().schedule())
                    || !next.details().place().equals(current.details().place())) {
                notices.send(NoticeKind.SERVICE_CHANGED, serving);
            }
            return id;
        });
    }

    /** The work is done, so nobody has to be told. */
    public void close(String subject, UUID id, int version) {
        end(subject, id, version, VolunteerEvent.Kind.CLOSED, each -> each.close(clock.instant()));
    }

    public void cancel(String subject, UUID id, String why, int version) {
        end(subject, id, version, VolunteerEvent.Kind.CANCELLED, each -> each.cancel(why, clock.instant()));
    }

    private void end(String subject, UUID id, int version, VolunteerEvent.Kind kind,
                     UnaryOperator<Opportunity> change) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        unitOfWork.run(() -> {
            final Opportunity ended = save(own(caller, id), version, change);
            log(ended, null, kind, caller.id());
            // Whoever still waits for an answer has to know that it will not come.
            notices.send(NoticeKind.SERVICE_CHANGED, involved(id, false).stream()
                    .filter(each -> kind == VolunteerEvent.Kind.CANCELLED || !isAssigned(id, each)).toList());
            return id;
        });
    }

    public List<Person> people(String subject, UUID id) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        final Opportunity opportunity = opportunities.findAll(List.of(id)).stream()
                .filter(each -> caller.ministries().containsKey(each.ministryId())).findFirst()
                .orElseThrow(VolunteerException::notFound);
        final LocalDate today = EnterServiceUseCase.today(clock);
        final List<Candidacy> found = candidacies.findIn(List.of(id));
        final Map<UUID, Identity> names = enter.names(found.stream().map(Candidacy::accountId).toList());
        return found.stream().filter(each -> names.containsKey(each.accountId()))
                .map(each -> new Person(each, names.get(each.accountId()), !opportunity.risk().needsClearance()
                        || clearances.findByAccount(each.accountId()).stream()
                                .anyMatch(given -> given.risk() == opportunity.risk() && given.isCurrent(today))))
                .toList();
    }

    public void answer(String subject, UUID id, UUID accountId, boolean accepted) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        unitOfWork.run(() -> {
            if (accepted) {
                enter.holdConsent(accountId);
            }
            // One at a time: the last place is given only once.
            final Opportunity opportunity = own(caller, id);
            final Candidacy answered = candidacies.find(id, accountId).orElseThrow(VolunteerException::notFound)
                    .answer(accepted, clock.instant());
            if (accepted) {
                requireAble(caller, opportunity, accountId);
            }
            candidacies.save(answered);
            log(opportunity, accountId, accepted ? VolunteerEvent.Kind.ASSIGNED : VolunteerEvent.Kind.DECLINED,
                    caller.id());
            notices.send(NoticeKind.SERVICE_CHANGED, List.of(accountId));
            return id;
        });
    }

    public void dismiss(String subject, UUID id, UUID accountId) {
        final MinistryLeaders.Organizer caller = leaders.organizer(subject);
        unitOfWork.run(() -> {
            final Opportunity opportunity = own(caller, id);
            candidacies.save(candidacies.find(id, accountId).orElseThrow(VolunteerException::notFound)
                    .dismiss(clock.instant()));
            log(opportunity, accountId, VolunteerEvent.Kind.DISMISSED, caller.id());
            notices.send(NoticeKind.SERVICE_CHANGED, List.of(accountId));
            return id;
        });
    }

    private void requireAble(MinistryLeaders.Organizer caller, Opportunity opportunity, UUID accountId) {
        if (!opportunity.isOpen()) {
            throw VolunteerException.over();
        }
        if (accountId.equals(caller.id())) {
            throw VolunteerException.invalid("A ti te debe aceptar otra persona.");
        }
        if (!enter.isReady(accountId)
                || enter.isApart(accountId, caller.ministries().get(opportunity.ministryId()))) {
            throw VolunteerException.notReady("Esa persona no puede servir aquí por ahora.");
        }
        if (involved(opportunity.id(), true).size() >= opportunity.details().capacity()) {
            throw VolunteerException.full();
        }
        final Risk risk = opportunity.risk();
        if (risk.needsClearance() && clearances.findUntilCommit(accountId, risk).map(Clearance::until)
                .filter(until -> !EnterServiceUseCase.today(clock).isAfter(until)).isEmpty()) {
            throw VolunteerException.notCleared();
        }
    }

    private Opportunity own(MinistryLeaders.Organizer caller, UUID id) {
        return opportunities.findForChange(id).filter(each -> caller.ministries().containsKey(each.ministryId()))
                .orElseThrow(VolunteerException::notFound);
    }

    private Opportunity save(Opportunity current, int version, UnaryOperator<Opportunity> change) {
        if (current.version() != version) {
            throw VolunteerException.changed();
        }
        final Opportunity next = change.apply(current);
        if (!opportunities.update(next)) {
            throw VolunteerException.changed();
        }
        return next;
    }

    private List<UUID> involved(UUID id, boolean onlyAssigned) {
        return candidacies.findIn(List.of(id)).stream().filter(each -> !onlyAssigned || each.isAssigned())
                .map(Candidacy::accountId).toList();
    }

    private boolean isAssigned(UUID id, UUID accountId) {
        return candidacies.find(id, accountId).filter(Candidacy::isAssigned).isPresent();
    }

    private void log(Opportunity opportunity, UUID accountId, VolunteerEvent.Kind kind, UUID by) {
        final Instant now = clock.instant();
        opportunities.log(new VolunteerEvent(opportunity.id(), accountId, opportunity.risk(), kind, by, now));
    }

    public record Desk(List<Ministry> ministries, List<Organized> services) {
    }

    public record Ministry(UUID id, String name) {
    }

    /** @param waiting how many wait for an answer */
    public record Organized(Opportunity opportunity, String ministry, int assigned, int waiting) {
    }

    /** @param cleared may do what is delicate about it, or nothing is */
    public record Person(Candidacy candidacy, Identity identity, boolean cleared) {
    }
}
