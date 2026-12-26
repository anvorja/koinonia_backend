package com.koinonia.talents.api;

import com.koinonia.talents.model.TalentCategory;
import com.koinonia.talents.model.TalentKind;
import com.koinonia.talents.usecase.ReviewTalentsUseCase;
import java.security.Principal;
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

/** Professions that someone asked the church to confirm. */
@RestController
@RequestMapping("/api/v1/admin/talent-reviews")
class TalentReviewController {
    private final ReviewTalentsUseCase reviewTalents;

    TalentReviewController(ReviewTalentsUseCase reviewTalents) {
        this.reviewTalents = reviewTalents;
    }

    @GetMapping
    List<WaitingResponse> waiting(Principal principal) {
        return reviewTalents.waiting(principal.getName()).stream().map(WaitingResponse::of).toList();
    }

    @PostMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(Principal principal, @PathVariable UUID id, @RequestBody ReviewBody body) {
        reviewTalents.answer(principal.getName(), id, body.accepted(), body.note(), body.version());
    }

    record ReviewBody(boolean accepted, String note, int version) {
    }

    record WaitingResponse(UUID id, TalentKind kind, TalentCategory category, String title, String description,
                           int version, UUID accountId, String displayName, String code) {
        static WaitingResponse of(ReviewTalentsUseCase.Waiting waiting) {
            return new WaitingResponse(waiting.talent().id(), waiting.talent().kind(), waiting.talent().category(),
                    waiting.talent().title(), waiting.talent().description(), waiting.talent().version(),
                    waiting.owner().id(), waiting.owner().displayName(), waiting.owner().code());
        }
    }
}
