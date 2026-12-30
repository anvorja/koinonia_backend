package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.groups.GroupMates;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.HomeOfferRepository;
import com.koinonia.groups.model.gateways.InterestRepository;
import com.koinonia.groups.model.gateways.MeetingRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.privacy.PersonalDataHolder;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Nothing about who opened their home or where stays longer than it is needed. */
public class EraseGroupsUseCase implements PersonalDataHolder {
    static final Duration KEPT = Duration.ofDays(90);
    static final Duration INTEREST_KEPT = Duration.ofDays(365);

    private final GroupRepository groups;
    private final MembershipRepository members;
    private final MeetingRepository meetings;
    private final InterestRepository interests;
    private final HomeOfferRepository homes;
    private final GroupMates mates;
    private final GroupLeaders leaders;
    private final Clock clock;

    public EraseGroupsUseCase(GroupRepository groups, MembershipRepository members, MeetingRepository meetings,
                              InterestRepository interests, HomeOfferRepository homes, GroupMates mates,
                              GroupLeaders leaders, Clock clock) {
        this.groups = groups;
        this.members = members;
        this.meetings = meetings;
        this.interests = interests;
        this.homes = homes;
        this.mates = mates;
        this.leaders = leaders;
        this.clock = clock;
    }

    /** An official group goes on without this person. */
    @Override
    public void erase(UUID accountId) {
        final Instant now = clock.instant();
        for (final Group found : groups.findByAccount(accountId)) {
            groups.findForChange(found.id()).ifPresent(group -> {
                if (accountId.equals(group.proposedBy()) && !group.isOfficial()) {
                    groups.delete(group.id());
                    return;
                }
                final Group unhosted = group.isHostedBy(accountId) ? group.withoutHost(now) : group;
                if (unhosted != group) {
                    groups.update(unhosted);
                }
                if (accountId.equals(unhosted.proposedBy())) {
                    groups.update(unhosted.withoutProposer(now));
                }
            });
        }
        members.deleteAll(accountId);
        interests.delete(List.of(accountId));
        homes.deleteByAccount(accountId);
    }

    /** Those that the church closed or rejected a while ago, the answers that nobody waits for and past meetings. */
    public int deleteOld() {
        final Instant now = clock.instant();
        final List<UUID> official = groups.findOfficial().stream().map(Group::id).toList();
        final Set<UUID> open = leaders.find(official).keySet();
        final List<UUID> closed = official.stream().filter(id -> !open.contains(id)).toList();
        closed.forEach(groups::delete);
        // Whoever leads or hosts one, without having been accepted by anyone.
        interests.delete(interests.findAll().stream().filter(each -> !mates.groupsOf(each).isEmpty()).toList());
        return closed.size() + groups.deleteRejectedBefore(now.minus(KEPT))
                + members.deleteDeclinedBefore(now.minus(Membership.WAIT))
                + interests.deleteBefore(now.minus(INTEREST_KEPT))
                + homes.deleteEndedBefore(OrganizeMeetingsUseCase.today(clock).minusDays(KEPT.toDays()))
                + meetings.deleteBefore(OrganizeMeetingsUseCase.today(clock));
    }
}
