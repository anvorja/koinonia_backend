package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.InterestRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A leader decides who enters their group, and nobody else sees who is in. Leading one says nothing about others. */
public class LeadMembersUseCase {
    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final InterestRepository interests;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public LeadMembersUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups,
                              MembershipRepository members, InterestRepository interests, Notices notices,
                              UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.interests = interests;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Person> people(String subject, UUID id) {
        requireLeader(subject, id);
        final List<Membership> found = members.findByGroup(id);
        final Map<UUID, Identity> names = enter.names(found.stream().map(Membership::accountId).toList());
        return found.stream().filter(each -> names.containsKey(each.accountId()))
                .map(each -> new Person(each, names.get(each.accountId()))).toList();
    }

    public void answer(String subject, UUID id, UUID accountId, boolean accepted) {
        final UUID leader = requireLeader(subject, id);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            if (accepted) {
                enter.holdConsents(accountId);
            }
            // One at a time: the last place is given only once.
            final Group group = groups.findForChange(id).orElseThrow(GroupException::notFound);
            final Membership answered = members.find(id, accountId).orElseThrow(GroupException::notFound)
                    .answer(accepted, now);
            if (accepted) {
                requireAble(accountId, group);
            }
            members.save(answered);
            if (accepted) {
                interests.delete(List.of(accountId));
            }
            groups.log(new GroupEvent(id, accepted ? GroupEvent.Kind.MEMBER_ACCEPTED
                    : GroupEvent.Kind.MEMBER_DECLINED, leader, now));
            notices.send(NoticeKind.GROUP_CHANGED, List.of(accountId));
            return id;
        });
    }

    public void remove(String subject, UUID id, UUID accountId) {
        final UUID leader = requireLeader(subject, id);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            groups.findForChange(id).orElseThrow(GroupException::notFound);
            members.find(id, accountId).filter(Membership::isIn).orElseThrow(GroupException::notFound);
            // Deleting it first takes away what they said about the next meetings.
            members.delete(id, accountId);
            members.save(new Membership(id, accountId, Membership.Status.DECLINED, null, now));
            groups.log(new GroupEvent(id, GroupEvent.Kind.MEMBER_REMOVED, leader, now));
            notices.send(NoticeKind.GROUP_CHANGED, List.of(accountId));
            return id;
        });
    }

    /** The leader makes the group in WhatsApp. Whoever does not want to be there still belongs to this one. */
    public void chatAt(String subject, UUID id, String link) {
        requireLeader(subject, id);
        unitOfWork.run(() -> {
            if (!groups.update(groups.findForChange(id).orElseThrow(GroupException::notFound)
                    .chatAt(link, clock.instant()))) {
                throw GroupException.changed();
            }
            return id;
        });
    }

    private void requireAble(UUID accountId, Group group) {
        if (group.isPaused()) {
            throw GroupException.paused();
        }
        if (!enter.isInCommunity(accountId) || enter.areApart(accountId, group.hostId())) {
            throw GroupException.notReady("Esa persona no puede entrar por ahora.");
        }
        if (members.count(List.of(group.id())).getOrDefault(group.id(), 0) >= group.details().capacity()) {
            throw GroupException.full();
        }
    }

    private UUID requireLeader(String subject, UUID id) {
        final UUID caller = enter.requireCommunity(subject);
        if (!leaders.ledBy(caller).contains(id)) {
            throw GroupException.notFound();
        }
        return caller;
    }

    public record Person(Membership membership, Identity identity) {
    }
}
