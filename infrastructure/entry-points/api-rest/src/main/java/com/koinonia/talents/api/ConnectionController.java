package com.koinonia.talents.api;

import com.koinonia.talents.model.Connection;
import com.koinonia.talents.model.ConnectionStatus;
import com.koinonia.talents.usecase.ConnectPeopleUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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

/** Requests for contact: one person asks and the other decides. */
@RestController
@RequestMapping("/api/v1/connections")
class ConnectionController {
    private final ConnectPeopleUseCase connectPeople;

    ConnectionController(ConnectPeopleUseCase connectPeople) {
        this.connectPeople = connectPeople;
    }

    @GetMapping
    List<ContactResponse> list(Principal principal) {
        return connectPeople.list(principal.getName()).stream().map(ContactResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ask(Principal principal, @RequestBody AskBody body) {
        connectPeople.ask(principal.getName(), body.talentId(), body.message(), body.sharePhone());
    }

    @PostMapping("/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody AnswerBody body) {
        connectPeople.answer(principal.getName(), id, body.accepted(), body.answer(), body.sharePhone());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(Principal principal, @PathVariable UUID id) {
        connectPeople.end(principal.getName(), id);
    }

    @PutMapping("/{id}/result")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void result(Principal principal, @PathVariable UUID id, @RequestBody ResultBody body) {
        connectPeople.result(principal.getName(), id, body.done());
    }

    /** @param done {@code null} to say nothing */
    record ResultBody(Boolean done) {
    }

    record AskBody(UUID talentId, String message, boolean sharePhone) {
    }

    record AnswerBody(boolean accepted, String answer, boolean sharePhone) {
    }

    /**
     * @param accountId {@code null} when the other person no longer shows their profile
     * @param done      whether it was done, as the caller says; {@code null} if they do not say
     * @param otherDone the same, from the other person
     * @param sharing   the caller lets the other person see their phone, or will if it is accepted
     */
    record ContactResponse(UUID id, boolean sent, UUID accountId, String displayName, String talent, String message,
                           ConnectionStatus status, String answer, String phone, boolean sharing,
                           Instant createdAt, Boolean done, Boolean otherDone) {
        static ContactResponse of(ConnectPeopleUseCase.Contact contact) {
            final Connection connection = contact.connection();
            return new ContactResponse(connection.id(), contact.sent(),
                    contact.reachable() ? contact.other().id() : null, contact.other().displayName(),
                    connection.talent(), connection.message(), connection.status(), connection.answer(),
                    contact.phone(), contact.sent() ? connection.fromPhone() : connection.toPhone(),
                    connection.createdAt(), contact.sent() ? connection.fromDone() : connection.toDone(),
                    contact.sent() ? connection.toDone() : connection.fromDone());
        }
    }
}
