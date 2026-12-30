package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.GroupMates;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Those who share a group. What is only for them asks here every time, so leaving works at once. */
public class MeetMatesUseCase implements GroupMates {
    private final GroupLeaders leaders;
    private final GroupRepository groups;
    private final MembershipRepository members;

    public MeetMatesUseCase(GroupLeaders leaders, GroupRepository groups, MembershipRepository members) {
        this.leaders = leaders;
        this.groups = groups;
        this.members = members;
    }

    @Override
    public Map<UUID, String> groupsOf(UUID accountId) {
        final Set<UUID> ids = new HashSet<>(leaders.ledBy(accountId));
        members.findByAccount(accountId).stream().filter(Membership::isIn).map(Membership::groupId)
                .forEach(ids::add);
        groups.findByAccount(accountId).stream().filter(each -> isHost(accountId, each)).map(Group::id)
                .forEach(ids::add);
        final List<UUID> going = groups.findAll(ids).stream().filter(MeetMatesUseCase::goesOn).map(Group::id).toList();
        return leaders.find(going).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, each -> each.getValue().name()));
    }

    @Override
    public Set<UUID> peopleOf(UUID groupId) {
        final Optional<Group> group = groups.find(groupId).filter(MeetMatesUseCase::goesOn);
        final GroupLeaders.Led led = leaders.find(List.of(groupId)).get(groupId);
        if (group.isEmpty() || led == null) {
            return Set.of();
        }
        final Set<UUID> people = new HashSet<>(led.leaders().stream().map(Identity::id).toList());
        members.findByGroup(groupId).stream().filter(Membership::isIn).map(Membership::accountId)
                .forEach(people::add);
        group.filter(Group::hostAgreed).map(Group::hostId).ifPresent(people::add);
        return people;
    }

    /** It reads each group once, instead of the groups of each person. */
    @Override
    public Set<UUID> inSome(Collection<UUID> accountIds) {
        final Map<UUID, Group> going = groups.findOfficial().stream().filter(MeetMatesUseCase::goesOn)
                .collect(Collectors.toMap(Group::id, Function.identity()));
        final Map<UUID, GroupLeaders.Led> led = leaders.find(going.keySet());
        final Set<UUID> inside = new HashSet<>();
        led.forEach((id, group) -> {
            group.leaders().forEach(each -> inside.add(each.id()));
            members.findByGroup(id).stream().filter(Membership::isIn).map(Membership::accountId).forEach(inside::add);
            if (going.get(id).hostAgreed()) {
                inside.add(going.get(id).hostId());
            }
        });
        inside.retainAll(accountIds);
        return inside;
    }

    private static boolean isHost(UUID accountId, Group group) {
        return group.hostAgreed() && group.isHostedBy(accountId);
    }

    private static boolean goesOn(Group group) {
        return group.isOfficial() && !group.isPaused();
    }
}
