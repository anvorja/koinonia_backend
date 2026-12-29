package com.koinonia.emergency.api;

import static com.koinonia.emergency.api.EmergencyController.nameOf;
import static com.koinonia.emergency.api.EmergencyController.secret;

import com.koinonia.access.Identity;
import com.koinonia.emergency.api.EmergencyController.BulletinResponse;
import com.koinonia.emergency.model.Aid;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Emergency;
import com.koinonia.emergency.model.Mission;
import com.koinonia.emergency.model.Need;
import com.koinonia.emergency.usecase.LeadEmergencyUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** For the pastors and those they authorize, who may have no role in the office. */
@RestController
@RequestMapping("/api/v1/emergencies")
class EmergencyLeadController {
    private final LeadEmergencyUseCase lead;

    EmergencyLeadController(LeadEmergencyUseCase lead) {
        this.lead = lead;
    }

    @GetMapping
    ResponseEntity<List<LedResponse>> led(Principal principal) {
        return secret(lead.led(principal.getName()).stream().map(LedResponse::of).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    OpenedResponse open(Principal principal, @RequestBody OpenBody body) {
        return new OpenedResponse(lead.open(principal.getName(), body.title(), body.zone(), body.closedZones(),
                body.message()));
    }

    @GetMapping("/{id}")
    ResponseEntity<BoardResponse> board(Principal principal, @PathVariable UUID id) {
        return secret(BoardResponse.of(lead.board(principal.getName(), id)));
    }

    @PostMapping("/{id}/bulletins")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void inform(Principal principal, @PathVariable UUID id, @RequestBody BulletinBody body) {
        lead.inform(principal.getName(), id, body.text(), body.official(), body.source(), body.link(),
                body.tellAll());
    }

    @PutMapping("/{id}/closed-zones")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void avoid(Principal principal, @PathVariable UUID id, @RequestBody ZonesBody body) {
        lead.avoid(principal.getName(), id, body.closedZones(), body.version());
    }

    @PostMapping("/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        lead.close(principal.getName(), id, body.version());
    }

    @PutMapping("/{id}/team/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void letIn(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId) {
        lead.letIn(principal.getName(), id, accountId);
    }

    @DeleteMapping("/{id}/team/{accountId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void takeOut(Principal principal, @PathVariable UUID id, @PathVariable UUID accountId) {
        lead.takeOut(principal.getName(), id, accountId);
    }

    @PostMapping("/{id}/tasks")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void send(Principal principal, @PathVariable UUID id, @RequestBody SendBody body) {
        lead.send(principal.getName(), id, body.accountId(), body.helpers(), body.safe());
    }

    @DeleteMapping("/{id}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void callOff(Principal principal, @PathVariable UUID id, @PathVariable UUID taskId) {
        lead.callOff(principal.getName(), id, taskId);
    }

    record OpenBody(String title, String zone, String closedZones, String message) {
    }

    record BulletinBody(String text, boolean official, String source, String link, boolean tellAll) {
    }

    record ZonesBody(String closedZones, int version) {
    }

    record VersionBody(int version) {
    }

    record SendBody(UUID accountId, List<UUID> helpers, boolean safe) {
    }

    record OpenedResponse(UUID id) {
    }

    /** @param summary {@code null} while it is open */
    record LedResponse(UUID id, String title, String zone, String closedZones, Instant openedAt, Instant closedAt,
                       Emergency.Summary summary, int version) {
        static LedResponse of(Emergency each) {
            return new LedResponse(each.id(), each.title(), each.zone(), each.closedZones(), each.openedAt(),
                    each.closedAt(), each.summary(), each.version());
        }
    }

    /**
     * @param well    how many answered that they are well
     * @param people  how many are with everyone who answered
     * @param pastor  decides who else sees this
     */
    record BoardResponse(LedResponse emergency, List<BulletinResponse> bulletins, int well, int people,
                         List<RequestResponse> requests, List<OfferedResponse> offers, List<PersonResponse> helpers,
                         List<PersonResponse> team, List<PersonResponse> trusted, boolean pastor) {
        static BoardResponse of(LeadEmergencyUseCase.Board board) {
            return new BoardResponse(LedResponse.of(board.emergency()),
                    board.bulletins().stream().map(BulletinResponse::of).toList(),
                    (int) board.answers().stream().filter(Answer::isWell).count(),
                    board.answers().stream().mapToInt(Answer::people).sum(),
                    board.answers().stream().filter(each -> !each.isWell()).map(each -> RequestResponse.of(each,
                            board.missions().stream().filter(one -> one.isOpen()
                                    && one.accountId().equals(each.accountId())).findFirst().orElse(null),
                            board.names())).toList(),
                    board.offers().stream().map(each -> new OfferedResponse(each.accountId(),
                            nameOf(board.names(), each.accountId()), each.aids().stream().sorted().toList(),
                            each.details())).toList(),
                    named(board.helpers(), board.names()), named(board.team(), board.names()),
                    named(board.trusted(), board.names()), board.pastor());
        }

        private static List<PersonResponse> named(Collection<UUID> ids, Map<UUID, Identity> names) {
            return ids.stream().map(each -> new PersonResponse(each, nameOf(names, each),
                    names.containsKey(each) ? names.get(each).code() : null)).toList();
        }
    }

    record RequestResponse(UUID accountId, String name, List<Need> needs, int people, String place, String note,
                           boolean helped, Instant at, SentResponse sent) {
        static RequestResponse of(Answer answer, Mission mission, Map<UUID, Identity> names) {
            return new RequestResponse(answer.accountId(), nameOf(names, answer.accountId()),
                    answer.needs().stream().sorted().toList(), answer.people(), answer.place(), answer.note(),
                    answer.helped(), answer.at(), mission == null ? null : new SentResponse(mission.id(),
                            mission.isGoing(), mission.helpers().stream().map(each -> new GoingResponse(
                                    nameOf(names, each), mission.accepted().contains(each))).toList()));
        }

        @Override
        public String toString() {
            return "RequestResponse[hidden]";
        }
    }

    record SentResponse(UUID id, boolean going, List<GoingResponse> helpers) {
    }

    record GoingResponse(String name, boolean accepted) {
    }

    record OfferedResponse(UUID accountId, String name, List<Aid> aids, String details) {
    }

    record PersonResponse(UUID id, String name, String code) {
    }
}
