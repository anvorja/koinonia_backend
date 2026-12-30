package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.GroupDemand;
import com.koinonia.groups.HomeAreas;
import com.koinonia.groups.HomePlanning;
import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.HomeOffer;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.HomeOfferRepository;
import com.koinonia.groups.model.gateways.InterestRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What people allow in their homes is respected here, whoever asks for it. */
public class PlanHomesUseCase implements HomePlanning {
    private static final Duration NOT_AGAIN = Duration.ofDays(14);
    /** Who leads and who hosts also need a chair. */
    private static final int ALREADY_THERE = 2;
    private static final String ABOUT = "Nos reunimos en una casa para leer la Biblia, orar y acompañarnos.";
    private static final String UNKNOWN_AREA = "Cali";

    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupDemand demand;
    private final HomeAreas areas;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final HomeOfferRepository offers;
    private final InterestRepository interests;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public PlanHomesUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupDemand demand, HomeAreas areas,
                            GroupRepository groups, MembershipRepository members, HomeOfferRepository offers,
                            InterestRepository interests, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.demand = demand;
        this.areas = areas;
        this.groups = groups;
        this.members = members;
        this.offers = offers;
        this.interests = interests;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public Homes homes(Slot slot) {
        final List<HomeOffer> usable = usable();
        final Map<UUID, List<Group>> hosted = hosted();
        final Map<UUID, Identity> names = enter.names(usable.stream().map(HomeOffer::accountId).toList());
        final Map<Boolean, List<HomeOffer>> split = usable.stream().collect(Collectors.partitioningBy(each ->
                fits(each, slot, hosted.getOrDefault(each.accountId(), List.of()))));
        return new Homes(usable.size(), split.get(true).stream().map(each -> {
            final HomeOffer.Terms terms = each.terms();
            return new Home(each.id(), each.accountId(), names.get(each.accountId()).displayName(),
                    terms.capacity() - ALREADY_THERE, isStepFree(terms), terms.parking(), terms.children(),
                    terms.availability() == HomeOffer.Availability.ASK_FIRST,
                    hosted.getOrDefault(each.accountId(), List.of()).size());
        }).toList(), split.get(false).stream().map(HomeOffer::accountId).toList());
    }

    private List<HomeOffer> usable() {
        final List<HomeOffer> approved = offers.findAll().stream()
                .filter(each -> each.status() == HomeOffer.Status.APPROVED && !each.paused()).toList();
        final Set<UUID> ready = enter.ready(approved.stream().map(HomeOffer::accountId).toList());
        return approved.stream().filter(each -> ready.contains(each.accountId())).toList();
    }

    private boolean isUsable(HomeOffer offer) {
        return offer.status() == HomeOffer.Status.APPROVED && !offer.paused() && enter.isInCommunity(offer.accountId())
                && enter.need(offer.accountId()).isEmpty();
    }

    @Override
    public List<Fit> alternatives(LocalTime time) {
        final List<HomeOffer> usable = usable();
        final Map<UUID, List<Group>> hosted = hosted();
        return Stream.of(DayOfWeek.values()).flatMap(day -> Stream.of(Rhythm.values()).map(rhythm -> new Fit(day,
                        rhythm, (int) usable.stream().filter(each -> fits(each, new Slot(day, time, rhythm),
                        hosted.getOrDefault(each.accountId(), List.of()))).count())))
                .filter(each -> each.homes() > 0).sorted(Comparator.comparingInt(Fit::homes).reversed()
                        .thenComparing(Fit::rhythm).thenComparing(Fit::day)).toList();
    }

    @Override
    public List<UUID> mayBeInvited(Collection<UUID> accounts) {
        final Set<UUID> offering = offers.findAll().stream().map(HomeOffer::accountId).collect(Collectors.toSet());
        return accounts.stream().filter(each -> !offering.contains(each)).filter(enter::isAdult).toList();
    }

    /** By who opens the door. Those that wait for an answer count too: the home could not be offered twice. */
    private Map<UUID, List<Group>> hosted() {
        final List<Group> official = groups.findOfficial();
        final Set<UUID> open = leaders.find(official.stream().map(Group::id).toList()).keySet();
        return Stream.concat(official.stream().filter(each -> open.contains(each.id())),
                        groups.findProposed().stream()).filter(each -> each.hostId() != null)
                .collect(Collectors.groupingBy(Group::hostId));
    }

    private static boolean fits(HomeOffer offer, Slot slot, List<Group> already) {
        return offer.terms().fits(slot.day(), slot.time(), slot.rhythm(),
                already.stream().map(each -> each.details().rhythm()).toList(),
                already.stream().map(each -> each.details().day()).collect(Collectors.toSet()));
    }

    private static boolean isStepFree(HomeOffer.Terms terms) {
        return terms.access() != HomeOffer.Access.STAIRS;
    }

    @Override
    public List<Going> going() {
        final Map<UUID, GroupDemand.Open> open = demand.open().stream()
                .collect(Collectors.toMap(GroupDemand.Open::id, Function.identity()));
        return groups.findAll(open.keySet()).stream().filter(Group::hostAgreed)
                .filter(each -> open.get(each.id()).free() > 0)
                .map(each -> new Going(each.id(), open.get(each.id()).name(), each.hostId(),
                        open.get(each.id()).free(), isStepFree(each))).toList();
    }

    /** Only when who hosts it said so. */
    private boolean isStepFree(Group group) {
        return group.hostId() != null && offers.findByAccount(group.hostId()).filter(each -> isStepFree(each.terms()))
                .isPresent();
    }

    /** Whoever hosts without having offered their home decides each change by themselves. */
    boolean allow(Group edited) {
        return offers.findByAccount(edited.hostId()).filter(this::isUsable).map(offer -> {
            final List<Group> others = hosted().getOrDefault(edited.hostId(), List.of()).stream()
                    .filter(each -> !each.id().equals(edited.id())).toList();
            return fits(offer, new Slot(edited.details().day(), edited.details().time(), edited.details().rhythm()),
                    others);
        }).orElse(true);
    }

    @Override
    public Map<UUID, Needs> seekers() {
        return interests.findAll(demand.interested()).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                each -> new Needs(each.getValue().near(), each.getValue().stepFree())));
    }

    @Override
    public void prepare(UUID offerId, Slot slot, String name, String leaderCode, int most) {
        final HomeOffer seen = offers.findAll().stream().filter(each -> each.id().equals(offerId)).findFirst()
                .orElseThrow(GroupException::offerNotFound);
        final UUID leader = enter.findReady(leaderCode);
        if (enter.areApart(leader, seen.accountId())) {
            throw GroupException.personNotFound();
        }
        unitOfWork.run(() -> {
            enter.holdConsents(leader, seen.accountId());
            // Read again: they may have paused it, or accepted another group, a moment ago.
            final HomeOffer offer = offers.findForChange(offerId).filter(this::isUsable)
                    .filter(each -> fits(each, slot, hosted().getOrDefault(each.accountId(), List.of())))
                    .orElseThrow(GroupException::offerChanged);
            if (groups.findByAccount(leader).stream().filter(each -> leader.equals(each.proposedBy()))
                    .filter(each -> !each.isOfficial()).count() >= Group.MAX_PROPOSALS) {
                throw GroupException.leaderBusy();
            }
            final Group group = Group.hostedBy(offer.accountId(), leader, new Group.Details(name, ABOUT,
                    areas.named(List.of(offer.accountId())).getOrDefault(offer.accountId(), UNKNOWN_AREA),
                    slot.day(), slot.time(), Math.min(most, offer.terms().capacity() - ALREADY_THERE),
                    slot.rhythm()), clock.instant());
            groups.add(group);
            notices.send(NoticeKind.GROUP_HOST_ASKED, List.of(offer.accountId()));
            if (!leader.equals(offer.accountId())) {
                notices.send(NoticeKind.GROUP_CHANGED, List.of(leader));
            }
            return group;
        });
    }

    @Override
    public int tell(Collection<UUID> seekers, UUID groupId) {
        final Instant now = clock.instant();
        final Group group = groups.find(groupId).orElseThrow(GroupException::notFound);
        return unitOfWork.run(() -> {
            // Nobody is told about the home of someone they blocked.
            final Set<UUID> told = interests.takeUntold(seekers.stream()
                    .filter(each -> !enter.areApart(each, group.hostId()))
                    .filter(each -> !enter.areApart(each, group.proposedBy())).toList(), now.minus(NOT_AGAIN), now);
            if (!told.isEmpty()) {
                notices.send(NoticeKind.GROUP_NEAR, List.copyOf(told));
            }
            return told.size();
        });
    }

    boolean isStepFreeHome(Group group) {
        return isStepFree(group);
    }

    @Override
    public boolean offers(String subject) {
        return offers.findByAccount(enter.requireCommunity(subject)).isPresent();
    }
}
