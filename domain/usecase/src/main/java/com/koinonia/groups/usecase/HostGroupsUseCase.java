package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupEvent;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Nobody offers the home of someone else: whoever lives there writes the address, and takes it back at any time. */
public class HostGroupsUseCase {
    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public HostGroupsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups, Notices notices,
                             UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public void agree(String subject, UUID id, String place) {
        final UUID caller = enter.requireReady(subject);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            enter.holdConsents(caller);
            final Group current = hosted(caller, id);
            save(current.open(place, now));
            if (!current.hostAgreed()) {
                groups.log(new GroupEvent(id, GroupEvent.Kind.HOST_AGREED, caller, now));
                tellOwners(current, caller);
                if (!current.isOfficial()) {
                    notices.send(NoticeKind.GROUP_WAITING, leaders.approvers().stream()
                            .filter(each -> !each.equals(current.proposedBy())).toList());
                }
            }
            return id;
        });
    }

    /** Says no, or stops hosting. The address is forgotten at once. */
    public void leave(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        final Instant now = clock.instant();
        unitOfWork.run(() -> {
            final Group current = hosted(caller, id);
            save(current.withoutHost(now));
            groups.log(new GroupEvent(id, GroupEvent.Kind.HOST_LEFT, caller, now));
            tellOwners(current, caller);
            return id;
        });
    }

    private Group hosted(UUID caller, UUID id) {
        return groups.findForChange(id).filter(each -> each.isHostedBy(caller)).orElseThrow(GroupException::notFound);
    }

    private void save(Group group) {
        if (!groups.update(group)) {
            throw GroupException.changed();
        }
    }

    private void tellOwners(Group group, UUID caller) {
        final Stream<UUID> owners = group.isOfficial()
                ? Stream.ofNullable(leaders.find(List.of(group.id())).get(group.id()))
                        .flatMap(led -> led.leaders().stream()).map(Identity::id)
                : Stream.ofNullable(group.proposedBy());
        notices.send(NoticeKind.GROUP_CHANGED, owners.filter(each -> !each.equals(caller)).toList());
    }
}
