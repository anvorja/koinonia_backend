package com.koinonia.newcomers.api;

import com.koinonia.access.Identity;
import com.koinonia.newcomers.model.Channel;
import com.koinonia.newcomers.model.Interest;
import com.koinonia.newcomers.model.Request;
import com.koinonia.newcomers.model.Welcome;
import com.koinonia.newcomers.usecase.AccompanyUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The team that receives who is new. */
@RestController
@RequestMapping("/api/v1/admin/newcomers")
class NewcomerAdminController {
    private final AccompanyUseCase accompany;

    NewcomerAdminController(AccompanyUseCase accompany) {
        this.accompany = accompany;
    }

    @GetMapping
    ResponseEntity<DeskResponse> desk(Principal principal) {
        final AccompanyUseCase.Desk desk = accompany.desk(principal.getName());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new DeskResponse(desk.cases().stream().map(CaseResponse::of).toList(),
                        desk.team().stream().map(CompanionResponse::of).toList()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void register(Principal principal, @RequestBody RegisterBody body) {
        accompany.register(principal.getName(), new AccompanyUseCase.Visitor(body.name(), body.channel(), body.phone(),
                body.interests(), body.allowed()));
    }

    @PutMapping("/{id}/companion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void give(Principal principal, @PathVariable UUID id, @RequestBody CompanionBody body) {
        accompany.give(principal.getName(), id, body.accountId(), body.version());
    }

    @PostMapping("/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void release(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        accompany.release(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/contact")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void contacted(Principal principal, @PathVariable UUID id, @RequestBody ContactBody body) {
        accompany.contacted(principal.getName(), id, body.nextStep(), body.version());
    }

    @PostMapping("/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(Principal principal, @PathVariable UUID id, @RequestBody VersionBody body) {
        accompany.end(principal.getName(), id, body.version());
    }

    /** @param allowed the visitor is an adult and lets the church keep this and contact them */
    record RegisterBody(String name, Channel channel, String phone, Set<Interest> interests, boolean allowed) {
        @Override
        public String toString() {
            return "RegisterBody[hidden]";
        }
    }

    /** @param accountId {@code null} for the caller */
    record CompanionBody(UUID accountId, int version) {
    }

    record ContactBody(String nextStep, int version) {
    }

    record VersionBody(int version) {
    }

    /** @param team whom may be chosen; empty when the caller does not choose */
    record DeskResponse(List<CaseResponse> cases, List<CompanionResponse> team) {
    }

    record CompanionResponse(UUID id, String name) {
        static CompanionResponse of(Identity person) {
            return new CompanionResponse(person.id(), person.displayName());
        }
    }

    /**
     * @param guest a visitor without the application
     * @param phone only for who accompanies them, as the message and the next step
     */
    record CaseResponse(UUID id, String name, boolean guest, Channel channel, List<Interest> interests, boolean mine,
                        boolean waiting, String companion, String phone, String message, String nextStep,
                        Instant createdAt, Instant contactedAt, int version) {
        static CaseResponse of(AccompanyUseCase.Case given) {
            final Welcome welcome = given.welcome();
            final Request request = welcome.request();
            final boolean mine = given.mine();
            return new CaseResponse(welcome.id(), given.name(), welcome.accountId() == null, request.channel(),
                    request.interests().stream().sorted().toList(), mine, welcome.isWaiting(), given.companion(),
                    mine ? request.phone() : null, mine ? request.message() : null,
                    mine ? welcome.nextStep() : null, welcome.createdAt(), welcome.contactedAt(), welcome.version());
        }
    }
}
