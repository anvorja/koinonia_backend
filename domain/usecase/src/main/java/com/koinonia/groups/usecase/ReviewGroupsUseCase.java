package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/** The pastor decides which groups are of the church. The application never does it by itself. */
public class ReviewGroupsUseCase {
    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final TellSeekersUseCase seekers;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ReviewGroupsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups,
                               MembershipRepository members, TellSeekersUseCase seekers, Notices notices,
                               UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.seekers = seekers;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Each one with the groups that already meet in the same zone, to decide with the whole picture. */
    public List<Waiting> waiting(String subject) {
        final UUID caller = leaders.approver(subject).id();
        final List<Group> proposed = groups.findProposed();
        final List<Group> official = groups.findOfficial();
        final Map<UUID, GroupLeaders.Led> open = leaders.find(official.stream().map(Group::id).toList());
        final Map<UUID, Integer> taken = members.count(open.keySet());
        final Map<UUID, Identity> names = enter.names(proposed.stream()
                .flatMap(each -> Stream.of(each.proposedBy(), each.hostId())).filter(id -> id != null).toList());
        return proposed.stream().map(each -> new Waiting(each, names.get(each.proposedBy()),
                each.hostId() == null ? null : names.get(each.hostId()), caller.equals(each.proposedBy()),
                official.stream().filter(other -> open.containsKey(other.id()) && !other.isPaused())
                        .filter(other -> other.details().zone().equalsIgnoreCase(each.details().zone()))
                        .map(other -> new Neighbor(open.get(other.id()).name(),
                                other.details().capacity() - taken.getOrDefault(other.id(), 0))).toList())).toList();
    }

    /** From here on it is of the church, and who proposed it leads it. */
    public void approve(String subject, UUID id, int version) {
        final UUID approver = leaders.approver(subject).id();
        final Group seen = groups.find(id).orElseThrow(GroupException::notFound);
        if (seen.hostId() == null) {
            throw GroupException.noHost();
        }
        decide(approver, id, version, GroupEvent.Kind.APPROVED, new UUID[] {seen.proposedBy(), seen.hostId()},
                current -> {
                    if (!enter.isInCommunity(current.hostId())) {
                        throw GroupException.noHost();
                    }
                    final Group approved = current.approve(clock.instant());
                    leaders.open(id, current.details().name(), current.proposedBy(), approver);
                    return approved;
                });
    }

    public void giveBack(String subject, UUID id, String why, int version) {
        decide(leaders.approver(subject).id(), id, version, GroupEvent.Kind.RETURNED, new UUID[0],
                current -> current.giveBack(why, clock.instant()));
    }

    public void reject(String subject, UUID id, String why, int version) {
        decide(leaders.approver(subject).id(), id, version, GroupEvent.Kind.REJECTED, new UUID[0],
                current -> current.reject(why, clock.instant()));
    }

    private void decide(UUID approver, UUID id, int version, GroupEvent.Kind kind, UUID[] held,
                        UnaryOperator<Group> change) {
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            enter.holdConsents(held);
            final Group current = groups.findForChange(id).orElseThrow(GroupException::notFound);
            if (approver.equals(current.proposedBy())) {
                throw GroupException.ownGroup();
            }
            if (current.version() != version || current.isOfficial()) {
                throw GroupException.changed();
            }
            if (!groups.update(change.apply(current))) {
                throw GroupException.changed();
            }
            groups.log(new GroupEvent(id, kind, approver, now));
            notices.send(NoticeKind.GROUP_CHANGED, Stream.of(current.proposedBy(), current.hostId())
                    .filter(each -> each != null).distinct().toList());
            if (kind == GroupEvent.Kind.APPROVED) {
                seekers.tell(current);
            }
            return id;
        });
    }

    /** @param host {@code null} while nobody offers their home */
    public record Waiting(Group group, Identity proposer, Identity host, boolean own, List<Neighbor> neighbors) {
    }

    public record Neighbor(String name, int spots) {
    }
}
