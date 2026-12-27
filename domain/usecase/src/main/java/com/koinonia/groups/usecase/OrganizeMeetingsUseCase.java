package com.koinonia.groups.usecase;

import com.koinonia.access.GroupLeaders;
import com.koinonia.access.Identity;
import com.koinonia.groups.GroupMates;
import com.koinonia.groups.model.Attendance;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupException;
import com.koinonia.groups.model.Meeting;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.model.gateways.GroupRepository;
import com.koinonia.groups.model.gateways.MeetingRepository;
import com.koinonia.groups.model.gateways.MembershipRepository;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.Notices;
import com.koinonia.shared.UnitOfWork;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The next meetings of a group. Who plans to go is said only by each one, and only the leader reads the names. */
public class OrganizeMeetingsUseCase {
    private static final ZoneId CHURCH = ZoneId.of("America/Bogota");

    private final EnterGroupsUseCase enter;
    private final GroupLeaders leaders;
    private final GroupMates mates;
    private final GroupRepository groups;
    private final MembershipRepository members;
    private final MeetingRepository meetings;
    private final Notices notices;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public OrganizeMeetingsUseCase(EnterGroupsUseCase enter, GroupLeaders leaders, GroupMates mates,
                                   GroupRepository groups, MembershipRepository members, MeetingRepository meetings,
                                   Notices notices, UnitOfWork unitOfWork, Clock clock) {
        this.enter = enter;
        this.leaders = leaders;
        this.mates = mates;
        this.groups = groups;
        this.members = members;
        this.meetings = meetings;
        this.notices = notices;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    static LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), CHURCH);
    }

    public Agenda agenda(String subject, UUID id) {
        final UUID caller = enter.requireCommunity(subject);
        final Group group = groups.find(id).orElseThrow(GroupException::notFound);
        if (!mates.groupsOf(caller).containsKey(id)) {
            throw GroupException.notFound();
        }
        final boolean leading = leaders.ledBy(caller).contains(id);
        final boolean member = members.find(id, caller).filter(Membership::isIn).isPresent();
        final Map<LocalDate, List<Attendance>> answers = meetings.findAnswers(id, today(clock)).stream()
                .collect(Collectors.groupingBy(Attendance::day));
        final Map<UUID, Identity> names = leading ? enter.names(answers.values().stream().flatMap(List::stream)
                .map(Attendance::accountId).toList()) : Map.of();
        return new Agenda(upcoming(group).stream().map(each -> {
            final List<Attendance> said = answers.getOrDefault(each.day(), List.of());
            return new Planned(each, each.timeOr(group.details().time()),
                    said.stream().filter(answer -> answer.accountId().equals(caller)).findFirst()
                            .map(Attendance::going).orElse(null),
                    leading ? new Replies(namesOf(said, names, true), namesOf(said, names, false)) : null);
        }).toList(), leading, member);
    }

    /** Another time, a topic, one more day, or a day without a meeting. */
    public void change(String subject, UUID id, LocalDate day, Meeting.Change change) {
        final UUID caller = enter.requireCommunity(subject);
        if (!leaders.ledBy(caller).contains(id)) {
            throw GroupException.notFound();
        }
        enter.count(subject);
        unitOfWork.run(() -> {
            final Group group = goingOn(id);
            final Meeting planned = Meeting.plan(group, day, change, today(clock));
            final Optional<Meeting> before = upcoming(group).stream().filter(each -> each.day().equals(day))
                    .findFirst();
            if (planned.extra() && planned.cancelled() && before.isEmpty()) {
                throw GroupException.noMeeting();
            }
            meetings.save(planned);
            if (planned.cancelled()) {
                meetings.deleteAnswers(id, day);
            }
            if (before.isEmpty() || before.get().cancelled() != planned.cancelled()
                    || !timeOf(before.get(), group).equals(timeOf(planned, group))) {
                tellEveryone(group, caller);
            }
            return id;
        });
    }

    /** @param going {@code null} to take the answer back */
    public void answer(String subject, UUID id, LocalDate day, Boolean going) {
        final UUID caller = enter.requireCommunity(subject);
        unitOfWork.run(() -> {
            // The leader may cancel that day right now, or take this person out.
            final Group group = goingOn(id);
            if (members.find(id, caller).filter(Membership::isIn).isEmpty()) {
                throw GroupException.notFound();
            }
            if (going == null) {
                meetings.deleteAnswer(id, caller, day);
                return id;
            }
            if (upcoming(group).stream().noneMatch(each -> each.day().equals(day) && !each.cancelled())) {
                throw GroupException.noMeeting();
            }
            meetings.saveAnswer(new Attendance(id, caller, day, going));
            return id;
        });
    }

    private Group goingOn(UUID id) {
        final Group group = groups.findForChange(id).filter(Group::isOfficial)
                .filter(each -> leaders.find(List.of(id)).containsKey(id)).orElseThrow(GroupException::notFound);
        if (group.isPaused()) {
            throw GroupException.paused();
        }
        return group;
    }

    private List<Meeting> upcoming(Group group) {
        final LocalDate today = today(clock);
        return Meeting.upcoming(group, meetings.findFrom(group.id(), today), today);
    }

    private void tellEveryone(Group group, UUID caller) {
        notices.send(NoticeKind.GROUP_CHANGED, mates.peopleOf(group.id()).stream()
                .filter(each -> !each.equals(caller)).toList());
    }

    private static LocalTime timeOf(Meeting meeting, Group group) {
        return meeting.timeOr(group.details().time());
    }

    private static List<String> namesOf(List<Attendance> said, Map<UUID, Identity> names, boolean going) {
        return said.stream().filter(each -> each.going() == going)
                .flatMap(each -> Stream.ofNullable(names.get(each.accountId())))
                .map(each -> Objects.requireNonNullElse(each.displayName(), "Sin nombre"))
                .sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    /** @param member whether the reader may say that they go: who leads or hosts does not need to */
    public record Agenda(List<Planned> meetings, boolean leading, boolean member) {
    }

    /**
     * @param going   what the reader said; {@code null} when nothing
     * @param replies only for the leader; {@code null} for the others
     */
    public record Planned(Meeting meeting, LocalTime time, Boolean going, Replies replies) {
    }

    public record Replies(List<String> going, List<String> notGoing) {
    }
}
