package com.koinonia.groups.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.koinonia.groups.model.Group;
import com.koinonia.groups.usecase.ReviewGroupsUseCase;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Only for those who decide which groups are of the church. */
@RestController
@RequestMapping("/api/v1/admin/groups")
class GroupAdminController {
    private final ReviewGroupsUseCase reviewGroups;

    GroupAdminController(ReviewGroupsUseCase reviewGroups) {
        this.reviewGroups = reviewGroups;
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

    record DecisionBody(String reason, int version) {
    }

    /**
     * @param host      {@code null} while nobody offers their home
     * @param neighbors official groups of the same zone, with the places they have left
     */
    record WaitingResponse(UUID id, String name, String about, String zone, DayOfWeek day,
                           @JsonFormat(pattern = "HH:mm") LocalTime time, int capacity, String proposer, String host,
                           boolean hostAgreed, String place, boolean own,
                           List<ReviewGroupsUseCase.Neighbor> neighbors, Instant createdAt, int version) {
        static WaitingResponse of(ReviewGroupsUseCase.Waiting waiting) {
            final Group group = waiting.group();
            final Group.Details details = group.details();
            return new WaitingResponse(group.id(), details.name(), details.about(), details.zone(), details.day(),
                    details.time(), details.capacity(),
                    waiting.proposer() == null ? null : waiting.proposer().displayName(),
                    waiting.host() == null ? null : waiting.host().displayName(), group.hostAgreed(), group.place(),
                    waiting.own(), waiting.neighbors(), group.createdAt(), group.version());
        }
    }
}
