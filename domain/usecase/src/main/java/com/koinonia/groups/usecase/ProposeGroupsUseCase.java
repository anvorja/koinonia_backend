package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.GroupStatus;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Prepares a group and finds a home for it. Until it is official only who proposed it changes it; then, its leader. */
public class ProposeGroupsUseCase {
    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public ProposeGroupsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupRepository groups,
                                MembershipRepository members, Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    public Group propose(String subject, Group.Details details, Home home) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        final Group group = home.isOwn() ? Group.atHome(caller, details, home.place(), clock.instant())
                : Group.hostedBy(enter.findHost(caller, home.hostCode()), caller, details, clock.instant());
        return unitOfWork.run(() -> {
            enter.holdConsents(caller, group.hostId());
            if (groups.findByAccount(caller).stream().filter(each -> caller.equals(each.proposedBy()))
                    .filter(each -> !each.isOfficial()).count() >= Group.MAX_PROPOSALS) {
                throw GroupException.tooMany();
            }
            groups.add(group);
            tell(group);
            return group;
        });
    }

    public void edit(String subject, UUID id, Group.Details details, int version) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        change(caller, id, version, new UUID[] {caller}, current -> {
            final Group edited = current.edit(details, clock.instant());
            if (edited.isOfficial()
                    && edited.details().capacity() < members.count(List.of(id)).getOrDefault(id, 0)) {
                throw GroupException.invalid("Cupos: ya entraron más personas que ese número.");
            }
            if (edited.hostAgreed()) {
                tell(edited);
            }
            return edited;
        });
    }

    /** The previous address is forgotten, and the new host has to agree. */
    public void move(String subject, UUID id, Home home, int version) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        final UUID host = home.isOwn() ? caller : enter.findHost(caller, home.hostCode());
        change(caller, id, version, new UUID[] {caller, host}, current -> {
            final Group moved = current.moveTo(host, home.isOwn() ? home.address() : null, clock.instant());
            tell(moved);
            return moved;
        });
    }

    /** Only before it is official: after that the church closes it. */
    public void withdraw(String subject, UUID id) {
        final UUID caller = enter.caller(subject);
        unitOfWork.run(() -> {
            final Group current = groups.findForChange(id).filter(each -> !each.isOfficial())
                    .filter(each -> caller.equals(each.proposedBy())).orElseThrow(GroupException::notFound);
            groups.delete(current.id());
            return id;
        });
    }

    private void change(UUID caller, UUID id, int version, UUID[] held, UnaryOperator<Group> change) {
        unitOfWork.run(() -> {
            enter.holdConsents(held);
            final Group current = groups.findForChange(id).filter(each -> isInCharge(caller, each))
                    .orElseThrow(GroupException::notFound);
            if (current.version() != version || !groups.update(change.apply(current))) {
                throw GroupException.changed();
            }
            if (current.isOfficial() && current.hostId() != null && !current.isHostedBy(caller)) {
                notices.send(NoticeKind.GROUP_CHANGED, List.of(current.hostId()));
            }
            return id;
        });
    }

    private boolean isInCharge(UUID caller, Group group) {
        return group.isOfficial() ? leaders.ledBy(caller).contains(group.id()) : caller.equals(group.proposedBy());
    }

    /** First to whoever hosts it, and to the pastor when nothing is missing. */
    private void tell(Group group) {
        if (!group.hostAgreed()) {
            notices.send(NoticeKind.GROUP_HOST_ASKED, List.of(group.hostId()));
        } else if (group.status() == GroupStatus.PROPOSED) {
            notices.send(NoticeKind.GROUP_WAITING, leaders.approvers().stream()
                    .filter(each -> !each.equals(group.proposedBy())).toList());
        }
    }

    /**
     * Where they would meet.
     *
     * @param hostCode code of who offers their home; blank when it is the home of the caller
     * @param place    address, only when it is the home of the caller
     */
    public record Home(String hostCode, String place) {
        boolean isOwn() {
            return hostCode == null || hostCode.isBlank();
        }

        String address() {
            return place == null ? "" : place;
        }

        @Override
        public String toString() {
            return "Home[hidden]";
        }
    }
}
