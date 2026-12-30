package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.groups.GroupDemand;
import com.koinonia.groups.GroupMates;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.Wish;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.InterestRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Someone wants a group near their home. The church opens it or not: this only says that they wait. */
public class WantGroupUseCase implements GroupDemand {
    private final EnterGroupsUseCase enter;
    private final GroupMates mates;
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final InterestRepository interests;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public WantGroupUseCase(EnterGroupsUseCase enter, GroupMates mates, GroupLeaders leaders, GroupRepository groups,
                            MembershipRepository members, InterestRepository interests, UnitOfWork unitOfWork,
                            Clock clock) {
        this.enter = enter;
        this.mates = mates;
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
        this.interests = interests;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    /** Since when they wait and what they need; empty when they do not. */
    public Optional<Wish> wish(String subject) {
        return interests.find(enter.requireCommunity(subject));
    }

    /** @param needs {@code null} to leave them as they were */
    public void ask(String subject, Needs needs) {
        final UUID caller = enter.requireReady(subject);
        enter.count(subject);
        unitOfWork.run(() -> {
            enter.holdConsents(caller);
            if (!mates.groupsOf(caller).isEmpty()) {
                throw GroupException.alreadyInOne();
            }
            interests.save(caller, clock.instant());
            if (needs != null) {
                interests.need(caller, needs.near(), needs.stepFree());
            }
            return caller;
        });
    }

    public void withdraw(String subject) {
        interests.delete(List.of(enter.caller(subject)));
    }

    @Override
    public List<Open> open() {
        final List<Group> going = groups.findOfficial().stream().filter(each -> !each.isPaused()).toList();
        final Map<UUID, GroupLeaders.Led> led = leaders.find(going.stream().map(Group::id).toList());
        final Map<UUID, Integer> taken = members.count(led.keySet());
        return going.stream().filter(each -> led.containsKey(each.id()) && !led.get(each.id()).leaders().isEmpty())
                .map(each -> new Open(each.id(), led.get(each.id()).name(), each.details().zone(),
                        Math.max(0, each.details().capacity() - taken.getOrDefault(each.id(), 0)))).toList();
    }

    @Override
    public Set<UUID> interested() {
        final Set<UUID> waiting = new HashSet<>(enter.inCommunity(interests.findAll()));
        waiting.removeAll(mates.inSome(waiting));
        return waiting;
    }

    public record Needs(boolean near, boolean stepFree) {
    }
}
