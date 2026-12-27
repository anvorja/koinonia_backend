package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** What the pastor does with the groups that the church already has. It never shows who is in them nor where. */
public class SuperviseGroupsUseCase {
    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public SuperviseGroupsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups,
                                  MembershipRepository members, Notices notices, UnitOfWork unitOfWork,
                                  Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public List<Official> official(String subject) {
        final UUID caller = leaders.approver(subject).id();
        final List<Group> found = groups.findOfficial();
        final Map<UUID, GroupLeaders.Led> open = leaders.find(found.stream().map(Group::id).toList());
        final Map<UUID, Integer> taken = members.count(open.keySet());
        return found.stream().filter(each -> open.containsKey(each.id())).map(each -> {
            final GroupLeaders.Led led = open.get(each.id());
            return new Official(each, led.name(), led.leaders().stream().map(Identity::displayName).toList(),
                    taken.getOrDefault(each.id(), 0), led.isLedBy(caller));
        }).sorted(Comparator.comparing(Official::name, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    public void pause(String subject, UUID id, String why, int version) {
        final UUID caller = leaders.approver(subject).id();
        change(caller, id, version, GroupEvent.Kind.PAUSED, current -> current.pause(why, clock.instant()));
    }

    /** Another person decides it when the caller leads the group. */
    public void resume(String subject, UUID id, int version) {
        final UUID caller = leaders.approver(subject).id();
        change(caller, id, version, GroupEvent.Kind.RESUMED, current -> {
            if (leaders.ledBy(caller).contains(id)) {
                throw GroupException.ownPause();
            }
            return current.resume(clock.instant());
        });
    }

    /** Whoever led it stops at once, and sees where it meets only if they host it. */
    public void changeLeader(String subject, UUID id, String code) {
        final UUID caller = leaders.approver(subject).id();
        enter.count(subject);
        final UUID next = enter.findLeader(caller, code);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            enter.holdConsents(next);
            final Group group = official(id);
            final GroupLeaders.Led led = leaders.find(List.of(id)).get(id);
            if (led.leaders().size() == 1 && led.isLedBy(next)) {
                throw GroupException.invalid("Esa persona ya lidera este grupo.");
            }
            if (enter.areApart(next, group.hostId())) {
                throw GroupException.personNotFound();
            }
            final Set<UUID> told = involved(group);
            leaders.replace(id, next, caller);
            members.delete(id, next);
            groups.log(new GroupEvent(id, GroupEvent.Kind.LEADER_CHANGED, caller, now));
            told.add(next);
            tell(told, caller);
            return id;
        });
    }

    private void change(UUID caller, UUID id, int version, GroupEvent.Kind kind, UnaryOperator<Group> change) {
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            final Group current = official(id);
            if (current.version() != version || !groups.update(change.apply(current))) {
                throw GroupException.changed();
            }
            groups.log(new GroupEvent(id, kind, caller, now));
            tell(involved(current), caller);
            return id;
        });
    }

    private Group official(UUID id) {
        return groups.findForChange(id).filter(Group::isOfficial)
                .filter(each -> leaders.find(List.of(id)).containsKey(id)).orElseThrow(GroupException::notFound);
    }

    private Set<UUID> involved(Group group) {
        final Set<UUID> people = new HashSet<>(leaders.find(List.of(group.id())).get(group.id()).leaders().stream()
                .map(Identity::id).toList());
        members.findByGroup(group.id()).stream().filter(Membership::isIn).map(Membership::accountId)
                .forEach(people::add);
        if (group.hostId() != null) {
            people.add(group.hostId());
        }
        return people;
    }

    private void tell(Set<UUID> people, UUID caller) {
        notices.send(NoticeKind.GROUP_CHANGED, people.stream().filter(each -> !each.equals(caller)).toList());
    }

    /** @param own the reader leads it, so somebody else has to make it go on */
    public record Official(Group group, String name, List<String> leaders, int people, boolean own) {
        @Override
        public String toString() {
            return "Official[" + group + "]";
        }
    }
}
