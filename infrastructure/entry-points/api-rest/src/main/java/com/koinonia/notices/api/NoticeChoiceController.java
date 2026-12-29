package com.koinonia.notices.api;

import com.koinonia.notices.NoticeTopic;
import com.koinonia.notices.usecase.ChooseNoticesUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Which notices reach the phones of the caller. */
@RestController
@RequestMapping("/api/v1/me/notice-choices")
class NoticeChoiceController {
    private final ChooseNoticesUseCase chooseNotices;

    NoticeChoiceController(ChooseNoticesUseCase chooseNotices) {
        this.chooseNotices = chooseNotices;
    }

    @GetMapping
    List<ChoiceResponse> view(Principal principal) {
        return chooseNotices.choices(principal.getName()).stream().map(ChoiceResponse::of).toList();
    }

    @PutMapping("/{topic}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void choose(Principal principal, @PathVariable NoticeTopic topic, @Valid @RequestBody ChoiceRequest request) {
        chooseNotices.choose(principal.getName(), topic, request.on());
    }

    /** @param office only for who has a role in the office */
    record ChoiceResponse(NoticeTopic topic, String title, String text, boolean office, boolean on) {
        static ChoiceResponse of(ChooseNoticesUseCase.Choice choice) {
            final NoticeTopic topic = choice.topic();
            return new ChoiceResponse(topic, topic.title(), topic.text(), topic.isForOffice(), choice.on());
        }
    }

    record ChoiceRequest(@NotNull(message = "Falta decir si quieres recibirlos.") Boolean on) {
    }
}
