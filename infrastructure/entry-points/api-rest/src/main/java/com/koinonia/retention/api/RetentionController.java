package com.koinonia.retention.api;

import com.koinonia.retention.model.Expired;
import com.koinonia.retention.usecase.ReviewExpiredUseCase;
import jakarta.validation.Valid;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/expired")
class RetentionController {
    private final ReviewExpiredUseCase review;

    RetentionController(ReviewExpiredUseCase review) {
        this.review = review;
    }

    @GetMapping
    ReviewResponse read(Principal principal) {
        final ReviewExpiredUseCase.Review found = review.read(principal.getName());
        return new ReviewResponse(found.due().stream().map(each -> new DueResponse(each.kind(), each.kind().title(),
                each.kind().period(), each.amount())).toList(),
                found.done().stream().map(each -> new DoneResponse(each.kind().title(), each.amount(), each.at()))
                        .toList());
    }

    @PostMapping("/{kind}/erasure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void erase(Principal principal, @PathVariable String kind, @Valid @RequestBody EraseRequest request) {
        review.erase(principal.getName(), kind, request.amount(), request.accepted());
    }

    /** @param amount the one that was read */
    record EraseRequest(int amount, boolean accepted) {
    }

    record DueResponse(Expired kind, String title, String period, int amount) {
    }

    record DoneResponse(String title, int amount, Instant at) {
    }

    record ReviewResponse(List<DueResponse> due, List<DoneResponse> done) {
    }
}
