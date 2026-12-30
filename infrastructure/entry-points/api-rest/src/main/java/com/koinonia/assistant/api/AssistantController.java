package com.koinonia.assistant.api;

import com.koinonia.assistant.model.Answer;
import com.koinonia.assistant.model.Request;
import com.koinonia.assistant.usecase.AskAssistantUseCase;
import com.koinonia.assistant.usecase.AskPersonUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Each person asks for themselves, and decides whether a person answers. */
@RestController
@RequestMapping("/api/v1/me/assistant")
class AssistantController {
    private final AskAssistantUseCase assistant;
    private final AskPersonUseCase person;
    private final EvenWait wait;

    AssistantController(AskAssistantUseCase assistant, AskPersonUseCase person, EvenWait wait) {
        this.assistant = assistant;
        this.person = person;
        this.wait = wait;
    }

    @GetMapping
    ResponseEntity<StateResponse> state(Principal principal) {
        return secret(new StateResponse(assistant.need(principal.getName()), assistant.model().title(),
                assistant.model().company(), assistant.pausedUntil(principal.getName()),
                person.mine(principal.getName()).stream().map(RequestResponse::of).toList()));
    }

    @PostMapping("/questions")
    ResponseEntity<Answer> ask(Principal principal, @RequestBody TextBody body) {
        final long start = System.nanoTime();
        final Answer answer = assistant.ask(principal.getName(), body.text());
        // Who is in danger reads the number at once.
        if (answer.kind() != Answer.Kind.DANGER) {
            wait.until(start);
        }
        return secret(answer);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void send(Principal principal, @RequestBody TextBody body) {
        person.send(principal.getName(), body.text());
    }

    @DeleteMapping("/requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(Principal principal, @PathVariable UUID id) {
        person.withdraw(principal.getName(), id);
    }

    static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    record TextBody(String text) {
    }

    /**
     * @param title       of the model of {@code company} that answers now
     * @param pausedUntil {@code null} when it is not paused for this person
     */
    record StateResponse(AskAssistantUseCase.Need need, String title, String company, Instant pausedUntil,
                         List<RequestResponse> requests) {
    }

    record RequestResponse(UUID id, String text, String answer, Instant createdAt) {
        static RequestResponse of(Request request) {
            return new RequestResponse(request.id(), request.text(), request.answer(), request.createdAt());
        }
    }
}
