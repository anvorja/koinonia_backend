package com.koinonia.emergency.api;

import com.koinonia.access.Identity;
import com.koinonia.emergency.model.Aid;
import com.koinonia.emergency.model.Answer;
import com.koinonia.emergency.model.Bulletin;
import com.koinonia.emergency.model.Need;
import com.koinonia.emergency.model.Offer;
import com.koinonia.emergency.usecase.FollowEmergencyUseCase;
import com.koinonia.emergency.usecase.GoToHelpUseCase;
import com.koinonia.emergency.usecase.KeepEmergencyUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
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

/** For the community, and for who goes to help. */
@RestController
@RequestMapping("/api/v1")
class EmergencyController {
    private final FollowEmergencyUseCase follow;
    private final GoToHelpUseCase go;

    EmergencyController(FollowEmergencyUseCase follow, GoToHelpUseCase go) {
        this.follow = follow;
        this.go = go;
    }

    @GetMapping("/community/emergencies")
    ResponseEntity<CurrentResponse> current(Principal principal) {
        final FollowEmergencyUseCase.Current current = follow.current(principal.getName());
        return secret(new CurrentResponse(current.open().stream().map(OwnResponse::of).toList(), current.need(),
                current.mayOpen()));
    }

    /** Without needs, the person is well. */
    @PutMapping("/me/emergencies/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        if (body.well()) {
            follow.sayWell(principal.getName(), id, body.people());
        } else {
            follow.askHelp(principal.getName(), id, body.needs(), body.people(), body.place(), body.note());
        }
    }

    @DeleteMapping("/me/emergencies/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forget(Principal principal, @PathVariable UUID id) {
        follow.forget(principal.getName(), id);
    }

    @PutMapping("/me/emergencies/{id}/offer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offer(Principal principal, @PathVariable UUID id, @RequestBody OfferBody body) {
        follow.offer(principal.getName(), id, body.aids(), body.details());
    }

    @DeleteMapping("/me/emergencies/{id}/offer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdrawOffer(Principal principal, @PathVariable UUID id) {
        follow.withdrawOffer(principal.getName(), id);
    }

    @GetMapping("/me/emergency-tasks")
    ResponseEntity<List<TaskResponse>> tasks(Principal principal) {
        return secret(go.mine(principal.getName()).stream().map(TaskResponse::of).toList());
    }

    @PostMapping("/me/emergency-tasks/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answerTask(Principal principal, @PathVariable UUID id, @RequestBody GoingBody body) {
        go.answer(principal.getName(), id, body.going());
    }

    @GetMapping("/me/emergency-tasks/{id}/place")
    ResponseEntity<PlaceResponse> place(Principal principal, @PathVariable UUID id) {
        final Answer answer = go.place(principal.getName(), id);
        return secret(new PlaceResponse(answer.place(), answer.note()));
    }

    @PostMapping("/me/emergency-tasks/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(Principal principal, @PathVariable UUID id) {
        go.finish(principal.getName(), id);
    }

    static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    static String nameOf(Map<UUID, Identity> names, UUID id) {
        final Identity identity = names.get(id);
        return identity == null || identity.displayName() == null ? "Sin nombre" : identity.displayName();
    }

    record AnswerBody(boolean well, Set<Need> needs, int people, String place, String note) {
        @Override
        public String toString() {
            return "AnswerBody[hidden]";
        }
    }

    record OfferBody(Set<Aid> aids, String details) {
    }

    record GoingBody(boolean going) {
    }

    record CurrentResponse(List<OwnResponse> open, KeepEmergencyUseCase.Need need, boolean mayOpen) {
    }

    record OwnResponse(UUID id, String title, String zone, String closedZones, Instant openedAt,
                       List<BulletinResponse> bulletins, AnswerResponse answer, OfferResponse offer, boolean coming) {
        static OwnResponse of(FollowEmergencyUseCase.Own own) {
            return new OwnResponse(own.emergency().id(), own.emergency().title(), own.emergency().zone(),
                    own.emergency().closedZones(), own.emergency().openedAt(),
                    own.bulletins().stream().map(BulletinResponse::of).toList(),
                    own.answer() == null ? null : AnswerResponse.of(own.answer()),
                    own.offer() == null ? null : OfferResponse.of(own.offer()), own.coming());
        }
    }

    /** @param source the authority; {@code null} when the church says it */
    record BulletinResponse(UUID id, String text, String source, String link, Instant at) {
        static BulletinResponse of(Bulletin bulletin) {
            return new BulletinResponse(bulletin.id(), bulletin.text(), bulletin.source(), bulletin.link(),
                    bulletin.at());
        }
    }

    record AnswerResponse(boolean well, List<Need> needs, int people, String place, String note, boolean helped) {
        static AnswerResponse of(Answer answer) {
            return new AnswerResponse(answer.isWell(), answer.needs().stream().sorted().toList(), answer.people(),
                    answer.place(), answer.note(), answer.helped());
        }
    }

    record OfferResponse(List<Aid> aids, String details) {
        static OfferResponse of(Offer offer) {
            return new OfferResponse(offer.aids().stream().sorted().toList(), offer.details());
        }
    }

    /** @param name of who needs help; {@code null} until everyone accepted */
    record TaskResponse(UUID id, String emergency, String zone, String closedZones, boolean accepted, boolean going,
                        List<String> helpers, String name, List<Need> needs, Integer people) {
        static TaskResponse of(GoToHelpUseCase.Task task) {
            final boolean going = task.mission().isGoing();
            return new TaskResponse(task.mission().id(), task.emergency().title(), task.emergency().zone(),
                    task.emergency().closedZones(), task.accepted(), going,
                    task.mission().helpers().stream().map(each -> nameOf(task.names(), each)).toList(),
                    going ? nameOf(task.names(), task.mission().accountId()) : null,
                    going ? task.answer().needs().stream().sorted().toList() : List.of(),
                    going ? task.answer().people() : null);
        }
    }

    record PlaceResponse(String place, String note) {
        @Override
        public String toString() {
            return "PlaceResponse[hidden]";
        }
    }
}
