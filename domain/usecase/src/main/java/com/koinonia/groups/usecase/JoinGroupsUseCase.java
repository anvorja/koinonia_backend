package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Finds a group and asks to join it. Where it meets is only for those who are in. */
public class JoinGroupsUseCase {
    private static final Comparator<Card> BY_ZONE = Comparator
            .comparing((Card card) -> card.group().details().zone(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(Card::name, String.CASE_INSENSITIVE_ORDER);

    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public JoinGroupsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups,
                             MembershipRepository members, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Never says where they meet, nor who hosts. */
    public Board board(String subject) {
        final UUID caller = enter.requireCommunity(subject);
        final List<Group> official = groups.findOfficial();
        final Map<UUID, GroupLeaders.Led> open = leaders.find(official.stream().map(Group::id).toList());
        final Map<UUID, Integer> taken = members.count(open.keySet());
        final Map<UUID, Membership.Status> own = own(caller);
        return new Board(official.stream().filter(each -> mayMeet(caller, each, open.get(each.id())))
                .map(each -> new Card(each, open.get(each.id()).name(), spots(each, taken),
                        open.get(each.id()).leaders(), own.get(each.id()), open.get(each.id()).isLedBy(caller)))
                .sorted(BY_ZONE).toList(), enter.need(caller).orElse(null));
    }

    /** Those that this person proposed, hosts, leads, is in or asked for. */
    public List<Own> mine(String subject) {
        final UUID caller = enter.requireCommunity(subject);
        final Map<UUID, Membership.Status> own = own(caller);
        final List<UUID> inCharge = leaders.ledBy(caller);
        final Set<UUID> others = new LinkedHashSet<>(own.keySet());
        others.addAll(inCharge);
        final Map<UUID, Group> found = Stream.concat(groups.findByAccount(caller).stream(),
                        groups.findAll(others).stream())
                .collect(Collectors.toMap(Group::id, Function.identity(), (one, same) -> one));
        final Map<UUID, GroupLeaders.Led> open = leaders.find(found.values().stream().filter(Group::isOfficial)
                .map(Group::id).toList());
        final Map<UUID, Integer> taken = members.count(open.keySet());
        final Map<UUID, Identity> names = enter.names(found.values().stream().map(Group::hostId)
                .filter(id -> id != null).toList());
        final List<Own> result = new ArrayList<>();
        for (final Group group : found.values()) {
            final GroupLeaders.Led led = open.get(group.id());
            if (group.isOfficial() && led == null) {
                // The church closed it.
                continue;
            }
            final boolean leading = inCharge.contains(group.id());
            final Membership.Status status = own.get(group.id());
            final boolean inside = leading || group.isHostedBy(caller)
                    || status == Membership.Status.IN && !enter.areApart(caller, group.hostId());
            final boolean knowsHost = inside || !group.isOfficial() && caller.equals(group.proposedBy());
            result.add(new Own(group, group.isOfficial() ? led.name() : group.details().name(),
                    spots(group, taken), led == null ? List.of() : led.leaders(),
                    knowsHost && group.hostId() != null ? names.get(group.hostId()) : null,
                    inside && (!group.isPaused() || group.isHostedBy(caller)) ? group.place() : null, status,
                    leading, group.isHostedBy(caller), caller.equals(group.proposedBy()),
                    leading ? waiting(group.id()) : 0,
                    inside && !group.isPaused() || leading ? group.chat() : null));
        }
        return result.stream().sorted(Comparator.comparing(Own::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public void ask(String subject, UUID id, String message) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        final Membership asked = Membership.ask(id, caller, message, clock.instant());
        unitOfWork.run(() -> {
            enter.holdConsents(caller);
            final Group group = groups.findForChange(id).filter(Group::isOfficial)
                    .orElseThrow(GroupException::notFound);
            final GroupLeaders.Led led = leaders.find(List.of(id)).get(id);
            if (!mayMeet(caller, group, led)) {
                throw GroupException.notFound();
            }
            if (led.isLedBy(caller) || group.isHostedBy(caller)) {
                throw GroupException.invalid("Ya haces parte de este grupo.");
            }
            if (members.find(id, caller).filter(each -> each.blocksAsking(clock.instant())).isPresent()) {
                throw GroupException.askLater();
            }
            if (spots(group, members.count(List.of(id))) < 1) {
                throw GroupException.full();
            }
            members.save(asked);
            notices.send(NoticeKind.GROUP_JOIN_ASKED, led.leaders().stream().map(Identity::id).toList());
            return id;
        });
    }

    /** Takes back what was asked, or leaves. The place stops being shown at once. After a no it changes nothing. */
    public void leave(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            if (members.find(id, caller).filter(each -> each.status() != Membership.Status.DECLINED).isPresent()) {
                members.delete(id, caller);
            }
            return id;
        });
    }

    /** A group is open, has somebody in charge, and nobody there was blocked by this person or the other way around. */
    private boolean mayMeet(UUID caller, Group group, GroupLeaders.Led led) {
        return led != null && !group.isPaused() && !enter.areApart(caller, group.hostId())
                && led.leaders().stream().noneMatch(leader -> enter.areApart(caller, leader.id()));
    }

    private Map<UUID, Membership.Status> own(UUID caller) {
        return members.findByAccount(caller).stream()
                .collect(Collectors.toMap(Membership::groupId, Membership::status));
    }

    private int waiting(UUID groupId) {
        return (int) members.findByGroup(groupId).stream().filter(each -> !each.isIn()).count();
    }

    private static int spots(Group group, Map<UUID, Integer> taken) {
        return Math.max(0, group.details().capacity() - taken.getOrDefault(group.id(), 0));
    }

    /** @param need what the reader has to do before asking; {@code null} when nothing */
    public record Board(List<Card> groups, EnterGroupsUseCase.Need need) {
    }

    /** @param status of the reader in the group; {@code null} when none */
    public record Card(Group group, String name, int spots, List<Identity> leaders, Membership.Status status,
                       boolean leading) {
    }

    /**
     * @param host    {@code null} when nobody hosts it or the reader may not know who
     * @param place   {@code null} when the reader may not know it; while it is paused only its host does
     * @param waiting how many asked to join, only for the leader
     * @param chat    {@code null} when there is none or the reader may not know it
     */
    public record Own(Group group, String name, int spots, List<Identity> leaders, Identity host, String place,
                      Membership.Status status, boolean leading, boolean hosting, boolean proposed, int waiting,
                      String chat) {
        @Override
        public String toString() {
            return "Own[" + group + "]";
        }
    }
}
