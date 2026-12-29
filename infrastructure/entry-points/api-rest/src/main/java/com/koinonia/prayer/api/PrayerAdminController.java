package com.koinonia.prayer.api;

import com.koinonia.prayer.model.Audience;
import com.koinonia.prayer.model.Prayer;
import com.koinonia.prayer.usecase.ReviewPrayersUseCase;
import java.security.Principal;
import java.time.Instant;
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

/** Only for the pastors, and for the super administrator what will be public. */
@RestController
@RequestMapping("/api/v1/admin/prayers")
class PrayerAdminController {
    private final ReviewPrayersUseCase reviewPrayers;

    PrayerAdminController(ReviewPrayersUseCase reviewPrayers) {
        this.reviewPrayers = reviewPrayers;
    }

    @GetMapping
    List<WaitingResponse> waiting(Principal principal) {
        return reviewPrayers.waiting(principal.getName()).stream().map(WaitingResponse::of).toList();
    }

    @GetMapping("/published")
    List<WaitingResponse> published(Principal principal) {
        return reviewPrayers.published(principal.getName()).stream().map(WaitingResponse::of).toList();
    }

    @PostMapping("/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publish(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewPrayers.publish(principal.getName(), id, body.version());
    }

    @PostMapping("/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void giveBack(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewPrayers.giveBack(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/{id}/reception")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(Principal principal, @PathVariable UUID id, @RequestBody DecisionBody body) {
        reviewPrayers.receive(principal.getName(), id, body.version());
    }

    record DecisionBody(String reason, int version) {
    }

    /**
     * @param author  {@code null} when the author did not want to be named
     * @param flagged the community already sees it and someone asked to read it again
     */
    record WaitingResponse(UUID id, Audience audience, String text, String thanks, String author, boolean anonymous,
                           boolean own, boolean flagged, Instant createdAt, int version) {
        static WaitingResponse of(ReviewPrayersUseCase.Waiting waiting) {
            final Prayer prayer = waiting.prayer();
            return new WaitingResponse(prayer.id(), prayer.audience(), prayer.text(), prayer.thanks(),
                    waiting.author(), prayer.anonymous(), waiting.own(), prayer.flagged(), prayer.createdAt(),
                    prayer.version());
        }
    }
}
