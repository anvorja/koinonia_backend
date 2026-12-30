package com.koinonia.groups.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.koinonia.groups.Rhythm;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.usecase.ReviewGroupsUseCase;
import com.koinonia.groups.usecase.SuperviseGroupsUseCase;
import java.security.Principal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Only for those who decide which groups are of the church. */
@RestController
@RequestMapping("/api/v1/admin/groups")
class GroupAdminController {
    private final ReviewGroupsUseCase reviewGroups;
    private final SuperviseGroupsUseCase superviseGroups;

    GroupAdminController(ReviewGroupsUseCase reviewGroups, SuperviseGroupsUseCase superviseGroups) {
        this.reviewGroups = reviewGroups;
        this.superviseGroups = superviseGroups;
    }

    @GetMapping
    List<WaitingResponse> waiting(Principal principal) {
        return reviewGroups.waiting(principal.getName()).stream().map(WaitingResponse::of).toList();
    }

    @PostMapping("/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewGroups.approve(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void giveBack(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewGroups.giveBack(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewGroups.reject(principal.getName(), id, body.reason(), body.version());
    }

    /** Those that the church already has, without addresses nor who is in them. */
    @GetMapping("/official")
    List<OfficialResponse> official(Principal principal) {
        return superviseGroups.official(principal.getName()).stream().map(OfficialResponse::of).toList();
    }

    @PostMapping("/{id}/pause")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void pause(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        superviseGroups.pause(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/{id}/resumption")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resume(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        superviseGroups.resume(principal.getName(), id, body.version());
    }

    @PutMapping("/{id}/leader")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeLeader(Principal principal, @PathVariable UUID id, @RequestBody LeaderBody body) {
        superviseGroups.changeLeader(principal.getName(), id, body.code());
    }

    record LeaderBody(String code) {
    }

    /** @param own the reader leads it, so somebody else has to make it go on */
    record OfficialResponse(UUID id, String name, String zone, DayOfWeek day,
                            @JsonFormat(pattern = "HH:mm") LocalTime time, int capacity, int people,
                            List<String> leaders, boolean paused, String pausedWhy, boolean own, int version) {
        static OfficialResponse of(SuperviseGroupsUseCase.Official official) {
            final Group group = official.group();
            final Group.Details details = group.details();
            return new OfficialResponse(group.id(), official.name(), details.zone(), details.day(), details.time(),
                    details.capacity(), official.people(), official.leaders(), group.isPaused(), group.pausedWhy(),
                    official.own(), group.version());
        }
    }

    record DecisionBody(String reason, int version) {
    }

    /**
     * @param host      {@code null} while nobody offers their home
     * @param neighbors official groups of the same zone, with the places they have left
     */
    record WaitingResponse(UUID id, String name, String about, String zone, DayOfWeek day,
                           @JsonFormat(pattern = "HH:mm") LocalTime time, int capacity, String proposer, String host,
                           boolean hostAgreed, String place, boolean own,
                           List<ReviewGroupsUseCase.Neighbor> neighbors, Instant createdAt, int version,
                           Rhythm rhythm) {
        static WaitingResponse of(ReviewGroupsUseCase.Waiting waiting) {
            final Group group = waiting.group();
            final Group.Details details = group.details();
            return new WaitingResponse(group.id(), details.name(), details.about(), details.zone(), details.day(),
                    details.time(), details.capacity(),
                    waiting.proposer() == null ? null : waiting.proposer().displayName(),
                    waiting.host() == null ? null : waiting.host().displayName(), group.hostAgreed(), group.place(),
                    waiting.own(), waiting.neighbors(), group.createdAt(), group.version(), details.rhythm());
        }
    }
}
