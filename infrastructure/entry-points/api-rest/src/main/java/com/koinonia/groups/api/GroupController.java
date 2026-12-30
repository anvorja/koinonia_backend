package com.koinonia.groups.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.koinonia.access.Identity;
import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.model.GroupStatus;
import com.koinonia.groups.model.Meeting;
import com.koinonia.groups.model.Membership;
import com.koinonia.groups.usecase.EnterGroupsUseCase;
import com.koinonia.groups.usecase.HostGroupsUseCase;
import com.koinonia.groups.usecase.JoinGroupsUseCase;
import com.koinonia.groups.usecase.LeadMembersUseCase;
import com.koinonia.groups.usecase.OrganizeMeetingsUseCase;
import com.koinonia.groups.usecase.ProposeGroupsUseCase;
import com.koinonia.groups.usecase.WantGroupUseCase;
import java.security.Principal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Groups that meet in a home: finding them, proposing them and being part of them. */
@RestController
@RequestMapping("/api/v1")
class GroupController {
    private final JoinGroupsUseCase joinGroups;
    private final ProposeGroupsUseCase proposeGroups;
    private final HostGroupsUseCase hostGroups;
    private final LeadMembersUseCase leadMembers;
    private final OrganizeMeetingsUseCase organizeMeetings;
    private final WantGroupUseCase wantGroup;

    GroupController(JoinGroupsUseCase joinGroups, ProposeGroupsUseCase proposeGroups, HostGroupsUseCase hostGroups,
                    LeadMembersUseCase leadMembers, OrganizeMeetingsUseCase organizeMeetings,
                    WantGroupUseCase wantGroup) {
        this.joinGroups = joinGroups;
        this.proposeGroups = proposeGroups;
        this.hostGroups = hostGroups;
        this.leadMembers = leadMembers;
        this.organizeMeetings = organizeMeetings;
        this.wantGroup = wantGroup;
    }

    @GetMapping("/community/groups")
    BoardResponse board(Principal principal) {
        final JoinGroupsUseCase.Board board = joinGroups.board(principal.getName());
        return new BoardResponse(board.groups().stream().map(CardResponse::of).toList(), board.need());
    }

    @PostMapping("/community/groups/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @PathVariable UUID id, @RequestBody AskBody body) {
        joinGroups.ask(principal.getName(), id, body.message());
    }

    @DeleteMapping("/community/groups/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(Principal principal, @PathVariable UUID id) {
        joinGroups.leave(principal.getName(), id);
    }

    @GetMapping("/me/group-interest")
    InterestResponse interest(Principal principal) {
        return wantGroup.wish(principal.getName())
                .map(wish -> new InterestResponse(wish.since(), wish.near(), wish.stepFree()))
                .orElseGet(() -> new InterestResponse(null, false, false));
    }

    /** @param needs older applications do not send it */
    @PutMapping("/me/group-interest")
    InterestResponse want(Principal principal, @RequestBody(required = false) WantGroupUseCase.Needs needs) {
        wantGroup.ask(principal.getName(), needs);
        return interest(principal);
    }

    @DeleteMapping("/me/group-interest")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stopWanting(Principal principal) {
        wantGroup.withdraw(principal.getName());
    }

    @GetMapping("/me/groups")
    List<OwnResponse> mine(Principal principal) {
        return joinGroups.mine(principal.getName()).stream().map(OwnResponse::of).toList();
    }

    @PostMapping("/groups/proposals")
    @ResponseStatus(HttpStatus.CREATED)
    CreatedResponse propose(Principal principal, @RequestBody ProposalBody body) {
        return new CreatedResponse(proposeGroups.propose(principal.getName(), body.details(),
                new ProposeGroupsUseCase.Home(body.hostCode(), body.place())).id());
    }

    @PutMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(Principal principal, @PathVariable UUID id, @RequestBody ProposalBody body) {
        proposeGroups.edit(principal.getName(), id, body.details(), body.version());
    }

    @PutMapping("/groups/{id}/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void move(Principal principal, @PathVariable UUID id, @RequestBody HomeBody body) {
        proposeGroups.move(principal.getName(), id, new ProposeGroupsUseCase.Home(body.hostCode(), body.place()),
                body.version());
    }

    @DeleteMapping("/groups/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal, @PathVariable UUID id) {
        proposeGroups.withdraw(principal.getName(), id);
    }

    /** Only the person who lives there. */
    @PutMapping("/groups/{id}/hosting")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void host(Principal principal, @PathVariable UUID id, @RequestBody PlaceBody body) {
        hostGroups.agree(principal.getName(), id, body.place());
    }

    @DeleteMapping("/groups/{id}/hosting")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stopHosting(Principal principal, @PathVariable UUID id) {
        hostGroups.leave(principal.getName(), id);
    }

    /** Only its leader. Without a link there is no group. */
    @PutMapping("/groups/{id}/chat")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void chat(Principal principal, @PathVariable UUID id, @RequestBody ChatBody body) {
        leadMembers.chatAt(principal.getName(), id, body.link());
    }

    @GetMapping("/groups/{id}/members")
    List<PersonResponse> people(Principal principal, @PathVariable UUID id) {
        return leadMembers.people(principal.getName(), id).stream().map(PersonResponse::of).toList();
    }

    @PostMapping("/groups/{id}/members/{accountId}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId,
                @RequestBody AnswerBody body) {
        leadMembers.answer(principal.getName(), id, accountId, body.accepted());
    }

    @DeleteMapping("/groups/{id}/members/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId) {
        leadMembers.remove(principal.getName(), id, accountId);
    }

    /** For those who are in, lead it or host it. */
    @GetMapping("/groups/{id}/meetings")
    AgendaResponse meetings(Principal principal, @PathVariable UUID id) {
        final OrganizeMeetingsUseCase.Agenda agenda = organizeMeetings.agenda(principal.getName(), id);
        return new AgendaResponse(agenda.meetings().stream().map(MeetingResponse::of).toList(), agenda.leading(),
                agenda.member());
    }

    @PutMapping("/groups/{id}/meetings/{day}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void plan(Principal principal, @PathVariable UUID id,
              @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
              @RequestBody MeetingBody body) {
        organizeMeetings.change(principal.getName(), id, day,
                new Meeting.Change(body.time(), body.topic(), body.cancelled()));
    }

    @PutMapping("/groups/{id}/meetings/{day}/attendance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void attend(Principal principal, @PathVariable UUID id,
                @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
                @RequestBody AttendanceBody body) {
        organizeMeetings.answer(principal.getName(), id, day, body.going());
    }

    @DeleteMapping("/groups/{id}/meetings/{day}/attendance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgetAttendance(Principal principal, @PathVariable UUID id,
                          @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        organizeMeetings.answer(principal.getName(), id, day, null);
    }

    /** @param since {@code null} when they do not wait for one */
    record InterestResponse(Instant since, boolean near, boolean stepFree) {
    }

    record AskBody(String message) {
    }

    record AnswerBody(boolean accepted) {
    }

    record PlaceBody(String place) {
    }

    record HomeBody(String hostCode, String place, int version) {
    }

    record ProposalBody(String name, String about, String zone, DayOfWeek day, LocalTime time, int capacity,
                        String hostCode, String place, int version, Rhythm rhythm) {
        Group.Details details() {
            return new Group.Details(name, about, zone, day, time, capacity, rhythm);
        }
    }

    record CreatedResponse(UUID id) {
    }

    record BoardResponse(List<CardResponse> groups, EnterGroupsUseCase.Need need) {
    }

    record CardResponse(UUID id, String name, String about, String zone, DayOfWeek day,
                        @JsonFormat(pattern = "HH:mm") LocalTime time, int spots, List<String> leaders,
                        Membership.Status status, boolean leading, Rhythm rhythm) {
        static CardResponse of(JoinGroupsUseCase.Card card) {
            final Group.Details details = card.group().details();
            return new CardResponse(card.group().id(), card.name(), details.about(), details.zone(), details.day(),
                    details.time(), card.spots(), card.leaders().stream().map(Identity::displayName).toList(),
                    card.status(), card.leading(), details.rhythm());
        }
    }

    /** @param place {@code null} when nobody wrote it or this person may not know it */
    record OwnResponse(UUID id, String name, String about, String zone, DayOfWeek day,
                       @JsonFormat(pattern = "HH:mm") LocalTime time, int capacity, int spots,
                       List<String> leaders, String host, boolean hostAgreed, String place, GroupStatus state,
                       boolean paused, String pausedWhy, String note, Membership.Status status,
                       boolean leading, boolean hosting, boolean proposed, int waiting, String chat,
                       int version, Rhythm rhythm) {
        static OwnResponse of(JoinGroupsUseCase.Own own) {
            final Group group = own.group();
            final Group.Details details = group.details();
            return new OwnResponse(group.id(), own.name(), details.about(), details.zone(), details.day(),
                    details.time(), details.capacity(), own.spots(),
                    own.leaders().stream().map(Identity::displayName).toList(),
                    own.host() == null ? null : own.host().displayName(), group.hostAgreed(), own.place(),
                    group.status(), group.isPaused(), own.leading() ? group.pausedWhy() : null,
                    own.proposed() ? group.note() : null, own.status(), own.leading(), own.hosting(),
                    own.proposed(), own.waiting(), own.chat(), group.version(), details.rhythm());
        }
    }

    /** @param time {@code null} for the usual one */
    record MeetingBody(LocalTime time, String topic, boolean cancelled) {
    }

    record ChatBody(String link) {
    }

    record AttendanceBody(boolean going) {
    }

    record AgendaResponse(List<MeetingResponse> meetings, boolean leading, boolean member) {
    }

    /** @param replies only for the leader; {@code null} for the others */
    record MeetingResponse(LocalDate day, @JsonFormat(pattern = "HH:mm") LocalTime time, String topic, boolean extra,
                           boolean cancelled, Boolean going, OrganizeMeetingsUseCase.Replies replies) {
        static MeetingResponse of(OrganizeMeetingsUseCase.Planned planned) {
            final Meeting meeting = planned.meeting();
            return new MeetingResponse(meeting.day(), planned.time(), meeting.topic(), meeting.extra(),
                    meeting.cancelled(), planned.going(), planned.replies());
        }
    }

    record PersonResponse(UUID accountId, String name, String code, Membership.Status status, String message,
                          Instant since) {
        static PersonResponse of(LeadMembersUseCase.Person person) {
            return new PersonResponse(person.identity().id(), person.identity().displayName(),
                    person.identity().code(), person.membership().status(), person.membership().message(),
                    person.membership().changedAt());
        }
    }
}
