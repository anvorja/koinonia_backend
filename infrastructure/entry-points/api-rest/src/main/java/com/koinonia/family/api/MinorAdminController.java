package com.koinonia.family.api;

import com.koinonia.family.model.Minor;
import com.koinonia.family.model.MinorStatus;
import com.koinonia.family.model.TieKind;
import com.koinonia.family.usecase.ReviewMinorsUseCase;
import com.koinonia.people.MinorRecord;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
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

/** Adults who say they represent a minor, for the office to confirm. */
@RestController
@RequestMapping("/api/v1/admin/minors")
class MinorAdminController {
    private final ReviewMinorsUseCase reviewMinors;

    MinorAdminController(ReviewMinorsUseCase reviewMinors) {
        this.reviewMinors = reviewMinors;
    }

    @GetMapping
    List<CaseResponse> list(Principal principal) {
        return reviewMinors.list(principal.getName()).stream().map(CaseResponse::of).toList();
    }

    @GetMapping("/{id}")
    ReviewResponse review(Principal principal, @PathVariable UUID id) {
        final ReviewMinorsUseCase.Review review = reviewMinors.review(principal.getName(), id);
        return new ReviewResponse(CaseResponse.of(review.found()), review.similar());
    }

    @PostMapping("/{id}/confirmation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(Principal principal, @PathVariable UUID id, @RequestBody ConfirmBody body) {
        reviewMinors.confirm(principal.getName(), id, body.recordId(), body.note(), body.version(), body.anyway());
    }

    @PostMapping("/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(Principal principal, @PathVariable UUID id, @RequestBody RejectBody body) {
        reviewMinors.reject(principal.getName(), id, body.reason(), body.version());
    }

    @PostMapping("/{id}/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void end(Principal principal, @PathVariable UUID id, @RequestBody EndBody body) {
        reviewMinors.end(principal.getName(), id, body.reason());
    }

    /** @param recordId the record the minor already had, or {@code null} to create it */
    record ConfirmBody(UUID recordId, String note, int version, boolean anyway) {
    }

    record RejectBody(String reason, int version) {
    }

    record EndBody(String reason) {
    }

    record CaseResponse(UUID id, TieKind kind, MinorStatus status, String legalName, LocalDate birthDate,
                        UUID adultId, String adultName, String adultCode, boolean self, int version,
                        Instant createdAt) {
        static CaseResponse of(ReviewMinorsUseCase.Case found) {
            final Minor minor = found.minor();
            return new CaseResponse(minor.id(), minor.kind(), minor.status(), found.legalName(), found.birthDate(),
                    minor.representative(), found.adult().displayName(), found.adult().code(), found.self(),
                    minor.version(), minor.createdAt());
        }
    }

    record ReviewResponse(CaseResponse found, List<MinorRecord> similar) {
    }
}
