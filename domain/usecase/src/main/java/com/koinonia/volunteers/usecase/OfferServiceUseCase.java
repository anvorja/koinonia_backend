package com.koinonia.volunteers.usecase;

import com.koinonia.access.Identity;
import com.koinonia.access.MinistryLeaders;
import com.koinonia.access.Quotas;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import com.koinonia.volunteers.model.Candidacy;
import com.koinonia.volunteers.model.Clearance;
import com.koinonia.volunteers.model.Opportunity;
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
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Someone finds where to serve and offers themselves. Nobody else in the community sees who did. */
public class OfferServiceUseCase {
    private final EnterServiceUseCase enter;
    private final MinistryLeaders leaders;
    private final Quotas quotas;
    private final OpportunityRepository opportunities;
    private final CandidacyRepository candidacies;
    private final ClearanceRepository clearances;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public OfferServiceUseCase(EnterServiceUseCase enter, MinistryLeaders leaders, Quotas quotas,
                               OpportunityRepository opportunities, CandidacyRepository candidacies,
                               ClearanceRepository clearances, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.quotas = quotas;
        this.opportunities = opportunities;
        this.candidacies = candidacies;
        this.clearances = clearances;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Those that receive people today, and also those where the reader already has an answer pending or a place. */
    public Board board(String subject) {
        final UUID caller = enter.requireCommunity(subject);
        final LocalDate today = EnterServiceUseCase.today(clock);
        final Map<UUID, MinistryLeaders.Led> ministries = leaders.ministries();
        final Map<UUID, Candidacy> own = candidacies.findByAccount(caller).stream()
                .collect(Collectors.toMap(Candidacy::opportunityId, Function.identity()));
        final List<Opportunity> found = Stream.concat(opportunities.findOpen().stream()
                        .filter(each -> each.receives(today)), opportunities.findAll(own.entrySet().stream()
                        .filter(each -> each.getValue().status() != Candidacy.Status.DECLINED)
                        .map(Map.Entry::getKey).toList()).stream())
                .collect(Collectors.toMap(Opportunity::id, Function.identity(), (one, same) -> one)).values().stream()
                .filter(each -> maySee(caller, ministries.get(each.ministryId()))).toList();
        final Map<UUID, Long> taken = candidacies.findIn(found.stream().map(Opportunity::id).toList()).stream()
                .filter(Candidacy::isAssigned)
                .collect(Collectors.groupingBy(Candidacy::opportunityId, Collectors.counting()));
        final List<Clearance> cleared = clearances.findByAccount(caller).stream()
                .filter(each -> each.isCurrent(today)).toList();
        return new Board(found.stream().map(each -> {
            final Candidacy mine = own.get(each.id());
            final MinistryLeaders.Led ministry = ministries.get(each.ministryId());
            return new Card(each, ministry.name(), ministry.leaders(),
                    Math.max(0, each.details().capacity() - taken.getOrDefault(each.id(), 0L).intValue()),
                    each.receives(today), mine == null ? null : mine.status(), ministry.isLedBy(caller),
                    cleared.stream().anyMatch(given -> given.risk() == each.risk()),
                    mine != null && mine.isAssigned() && each.isOpen() ? each.details().chat() : null);
        }).sorted((one, other) -> other.opportunity().createdAt().compareTo(one.opportunity().createdAt())).toList(),
                cleared, enter.need(caller).orElse(null));
    }

    public void offer(String subject, UUID id, String message) {
        final UUID caller = enter.requireReady(subject);
        quotas.offerService(subject);
        final Instant now = clock.instant();
        final LocalDate today = EnterServiceUseCase.today(clock);
        final Candidacy offered = Candidacy.offer(id, caller, message, now);
        unitOfWork.run(() -> {
            enter.holdConsent(caller);
            final Opportunity opportunity = opportunities.findForChange(id).orElseThrow(VolunteerException::notFound);
            final MinistryLeaders.Led ministry = leaders.ministries().get(opportunity.ministryId());
            if (!maySee(caller, ministry)) {
                throw VolunteerException.notFound();
            }
            if (!opportunity.receives(today)) {
                throw VolunteerException.over();
            }
            if (ministry.isLedBy(caller)) {
                throw VolunteerException.invalid("Ya diriges este ministerio.");
            }
            if (candidacies.find(id, caller).filter(each -> each.blocksAsking(now)).isPresent()) {
                throw VolunteerException.askLater();
            }
            if (candidacies.findIn(List.of(id)).stream().filter(Candidacy::isAssigned).count()
                    >= opportunity.details().capacity()) {
                throw VolunteerException.full();
            }
            candidacies.save(offered);
            tell(caller, opportunity, ministry, today);
            return id;
        });
    }

    /** Takes back what was offered, or stops serving. After a no it changes nothing. */
    public void leave(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            opportunities.findForChange(id).ifPresent(opportunity -> candidacies.find(id, caller)
                    .filter(each -> each.status() != Candidacy.Status.DECLINED).ifPresent(left -> {
                        candidacies.delete(id, caller);
                        if (left.isAssigned() && opportunity.isOpen()) {
                            opportunities.log(new VolunteerEvent(id, caller, opportunity.risk(),
                                    VolunteerEvent.Kind.LEFT, caller, clock.instant()));
                            // The ministry has to look for someone else.
                            final MinistryLeaders.Led ministry = leaders.ministries().get(opportunity.ministryId());
                            if (ministry != null) {
                                notices.send(NoticeKind.SERVICE_LEFT, ids(ministry));
                            }
                        }
                    }));
            return id;
        });
    }

    private void tell(UUID caller, Opportunity opportunity, MinistryLeaders.Led ministry, LocalDate today) {
        final List<UUID> clearers = leaders.clearers().stream().filter(each -> !each.equals(caller)).toList();
        notices.send(NoticeKind.SERVICE_OFFERED, ministry.leaders().isEmpty() ? clearers : ids(ministry));
        if (opportunity.risk().needsClearance() && clearances.findByAccount(caller).stream()
                .noneMatch(each -> each.risk() == opportunity.risk() && each.isCurrent(today))) {
            notices.send(NoticeKind.CLEARANCE_WAITING, clearers);
        }
    }

    private boolean maySee(UUID caller, MinistryLeaders.Led ministry) {
        return ministry != null && !enter.isApart(caller, ministry);
    }

    private static List<UUID> ids(MinistryLeaders.Led ministry) {
        return ministry.leaders().stream().map(Identity::id).toList();
    }

    /**
     * @param cleared delicate tasks that the reader may do today
     * @param need    what the reader has to do before offering themselves; {@code null} when nothing
     */
    public record Board(List<Card> services, List<Clearance> cleared, EnterServiceUseCase.Need need) {
    }

    /**
     * @param receives people may still offer themselves
     * @param status   of the reader; {@code null} when none
     * @param leading  the reader leads that ministry
     * @param cleared  the reader may do what is delicate about it
     * @param chat     only when the reader was accepted; the one inside {@code opportunity} is not for them
     */
    public record Card(Opportunity opportunity, String ministry, List<Identity> leaders, int spots, boolean receives,
                       Candidacy.Status status, boolean leading, boolean cleared, String chat) {
    }
}
